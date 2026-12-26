package com.lumina.lmb.assembly;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;

import org.jetbrains.annotations.Nullable;

import com.lumina.lmb.LuminaMultiBlock;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import appeng.api.config.Actionable;
import appeng.api.ids.AEComponents;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.util.ConfigInventory;
import appeng.util.SettingsFrom;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 庫存總成: keeps a multiblock machine at work without any order, as GregTech's ME stocking input does. The player marks
 * materials, or lets {@link AutoPull} mark what the network has; whenever the machine has nothing ordered to do, a batch of
 * them, as large as the machine and the network's stock allow, is drawn from the ME network and kept here as an order like those
 * of a pattern assembly. The products go back into the network the same way.
 * <p>
 * Which recipes: those the marks alone cover, moulds and the like included, each if it uses a mark no recipe with more
 * materials uses already, so a mark meant for a big recipe is not eaten by a small one. Of recipes that need a
 * {@link AssemblyRecipe#circuit} those of the one chosen here run.
 */
public class StockAssemblyBlockEntity extends AssemblyBlockEntity {
    /** as many as the machines can check at a time */
    public static final int MARKS = 64;
    public static final int MAX_CIRCUIT = 999;
    /** Marks have no amount: with this much of each, every recipe made of them only is covered; sums of it are still far from overflowing. */
    private static final long PLENTY = 1L << 50;
    /** How often the network is looked through for things to mark, and at most how many new kinds of things a look checks. */
    private static final int PULL_TICKS = 50, PULL_CHECKS = 512;
    /** After finding nothing in the network, this long until the next look. */
    private static final int LOOK_AGAIN_TICKS = 5;
    /** With more recipes than the machine has lines, how long each has one. */
    private static final int TURN_TICKS = 20;
    /** sent to the screen */
    private static final int MAX_CHOICES = 256;

    /** What marks the materials: the player, or the network's stock of the things the machine has a recipe for. */
    public enum AutoPull {
        OFF, ALL, ITEMS,
        /** and whatever else is no item */
        FLUIDS;

        boolean wants(AEKey key) {
            return this == ALL || this != OFF && key instanceof AEItemKey == (this == ITEMS);
        }
    }

    private AutoPull autoPull = AutoPull.OFF;
    /** off: no new batches; those here are still done */
    private boolean working = true;
    /** 0 for none */
    private int circuit;
    /** what the network marked; the player's marks are kept meanwhile */
    private List<AEKey> pulled = List.of();
    private long nextPull;
    /** whether a recipe wants a thing, as far as asked since the machines or recipes last changed */
    private final Map<AEKey, Boolean> wanted = new HashMap<>();
    private @Nullable List<AssemblyRecipe> wanting;

    private final ConfigInventory marks = ConfigInventory.configTypes(MARKS).changeListener(this::marksChanged).build();
    /** null = to be found from the marks again */
    private @Nullable List<Marked> made;
    /** a bit for each mark no recipe uses */
    private long unused;
    /** by circuit, what the marks can make with it */
    private final Map<Integer, Set<AEKey>> choices = new TreeMap<>();
    private final Map<AssemblyRecipes, Turn> turns = new HashMap<>();

    /** For a kind of machine: when to look into the network again, and the recipe last drawn for: the next one has its turn. */
    private static final class Turn {
        long nextLook;
        int last;
    }

    /** After nothing was found it rests a while; not so if a machine that runs several recipes just finished one of them. */
    public void lookAgain(AssemblyRecipes machine) {
        Turn turn = turns.get(machine);
        if (turn != null)
            turn.nextLook = 0;
    }

    /** A recipe that runs by itself, and the kind of machine that has it. */
    private record Marked(AssemblyRecipes machine, AssemblyRecipe recipe) {
    }

    public StockAssemblyBlockEntity(BlockPos pos, BlockState state) {
        super(AssemblyContent.STOCK_ENTITY.get(), pos, state);
        getMainNode().setVisualRepresentation(AssemblyContent.STOCK.get());
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, StockAssemblyBlockEntity assembly) {
        assembly.tick(level);
    }

    @Override
    void looked(boolean changed) {
        if (changed)
            forget();
        if (autoPull != AutoPull.OFF && level.getGameTime() >= nextPull)
            pull();
        // what is not marked any more, or has no machine to be made in, goes back
        for (AssemblyOrder order : orders) {
            if (order.left > 0 && (machines.isEmpty() || made().stream().noneMatch(m -> m.recipe.id().equals(order.id)))) {
                order.giveUp();
                saveChanges();
            }
        }
    }

    // ── marks ──

    public ConfigInventory getMarks() {
        return marks;
    }

    public AutoPull autoPull() {
        return autoPull;
    }

    public void setAutoPull(AutoPull mode) {
        if (mode == autoPull)
            return;
        autoPull = mode;
        pulled = List.of();
        forget();
        saveChanges();
    }

    public boolean isWorking() {
        return working;
    }

    public void setWorking(boolean working) {
        this.working = working;
        saveChanges();
    }

    public int circuit() {
        return circuit;
    }

    public void setCircuit(int number) {
        circuit = Math.max(0, Math.min(MAX_CIRCUIT, number));
        forget();
        saveChanges();
    }

    /** For the screen: what each circuit would make of the marks, with the circuit's number as the amount. */
    public List<GenericStack> choices() {
        made();
        return choices.entrySet().stream().flatMap(e -> e.getValue().stream().map(what -> new GenericStack(what, e.getKey())))
                .limit(MAX_CHOICES).toList();
    }

    private void marksChanged() {
        forget();
        saveChanges();
    }

    /** What was found out from the marks and recipes is to be found out again. */
    private void forget() {
        made = null;
        wanted.clear();
        wanting = null;
        nextPull = 0;
    }

    /** What is marked in a slot, by the player or by the network. */
    private @Nullable AEKey mark(int slot) {
        return autoPull == AutoPull.OFF ? marks.getKey(slot) : slot < pulled.size() ? pulled.get(slot) : null;
    }

    /** For the screen: what is marked in each slot (null for nothing) and how much of it the network has. */
    public List<@Nullable GenericStack> stocks() {
        IGrid grid = activeGrid();
        KeyCounter stock = grid == null ? new KeyCounter() : grid.getStorageService().getCachedInventory();
        List<@Nullable GenericStack> stocks = new ArrayList<>();
        for (int i = 0; i < MARKS; i++) {
            AEKey key = mark(i);
            stocks.add(key == null ? null : new GenericStack(key, stock.get(key)));
        }
        return stocks;
    }

    /**
     * Marks what the network has and a recipe wants. What is marked already stays in its place while there is any of it, in the
     * network or in a batch here: a batch whose material is not marked any more would be given back.
     */
    private void pull() {
        IGrid grid = activeGrid();
        if (grid == null)
            return;
        KeyCounter stock = grid.getStorageService().getCachedInventory();
        Map<AEKey, Long> here = new HashMap<>();
        for (AssemblyOrder order : orders)
            order.addMaterials(here);
        Set<AEKey> found = new LinkedHashSet<>();
        for (AEKey key : pulled)
            if (here.containsKey(key) || stock.get(key) > 0 && wants(key))
                found.add(key);
        int checks = 0;
        for (var entry : stock) {
            if (found.size() >= MARKS || checks >= PULL_CHECKS)
                break;
            AEKey key = entry.getKey();
            if (entry.getLongValue() <= 0 || !autoPull.wants(key))
                continue;
            if (!wanted.containsKey(key))
                checks++;
            if (wants(key))
                found.add(key);
        }
        nextPull = checks >= PULL_CHECKS ? 0 : level.getGameTime() + PULL_TICKS;
        List<AEKey> now = List.copyOf(found);
        if (!now.equals(pulled)) {
            pulled = now;
            made = null;
        }
    }

    /** Whether a recipe takes it. */
    private boolean wants(AEKey key) {
        if (wanting == null) {
            wanting = new ArrayList<>();
            for (AssemblyRecipes machine : machines)
                wanting.addAll(machine.all(level));
        }
        return wanted.computeIfAbsent(key, k -> wanting.stream().anyMatch(recipe -> recipe.takes(k)));
    }

    public long unusedMarks() {
        made();
        return unused;
    }

    private Map<AEKey, Long> marked() {
        Map<AEKey, Long> amounts = new LinkedHashMap<>();
        for (int i = 0; i < MARKS; i++)
            if (mark(i) != null)
                amounts.put(mark(i), PLENTY);
        return amounts;
    }

    // ── what it makes ──

    private List<Marked> made() {
        if (made != null || level == null)
            return made == null ? List.of() : made;
        Map<AEKey, Long> have = marked();
        List<Marked> found = new ArrayList<>();
        Set<AEKey> used = new HashSet<>();
        choices.clear();
        // in no machine yet: as if in all, so that the marks can be set up before
        for (AssemblyRecipes machine : have.isEmpty() ? List.<AssemblyRecipes>of() : machines.isEmpty() ? Assemblies.all() : machines) {
            Set<AEKey> usedHere = new HashSet<>();
            for (AssemblyRecipe recipe : machine.covered(level, have)) {
                if (recipe.circuit() != 0) {
                    if (!recipe.outputs().isEmpty())
                        choices.computeIfAbsent(recipe.circuit(), k -> new LinkedHashSet<>()).add(recipe.outputs().get(0).what());
                    if (recipe.circuit() != circuit) {
                        used.addAll(recipe.uses(have));     // good for something, only not now
                        continue;
                    }
                }
                if (usedHere.addAll(recipe.uses(have)))
                    found.add(new Marked(machine, recipe));
            }
            used.addAll(usedHere);
        }
        unused = 0;
        for (int i = 0; i < marks.size(); i++)
            if (autoPull == AutoPull.OFF && marks.getKey(i) != null && !used.contains(marks.getKey(i)))
                unused |= 1L << i;
        return made = found;
    }

    private List<AssemblyRecipe> made(AssemblyRecipes machine) {
        return made().stream().filter(m -> m.machine == machine).map(Marked::recipe).toList();
    }

    // ── drawing materials ──

    /** For a machine with several lines: a batch of up to {@code most} runs for each of {@code lines} recipes, unless there is one still. */
    public void prepare(Level level, AssemblyRecipes machine, int lines, long most) {
        IGrid grid = activeGrid();
        long now = level.getGameTime();
        Turn turn = turns.computeIfAbsent(machine, m -> new Turn());
        if (grid == null || !working || now < turn.nextLook)
            return;
        List<AssemblyRecipe> recipes = made(machine);
        int first = recipes.size() <= lines ? 0 : (int) (now / TURN_TICKS % recipes.size());
        Map<AEKey, Long> have = null;
        boolean any = false;
        for (int i = 0; i < Math.min(lines, recipes.size()); i++) {
            AssemblyRecipe recipe = recipes.get((first + i) % recipes.size());
            if (has(recipe)) {
                any = true;
                continue;
            }
            if (have == null)
                have = available(grid);
            any |= draw(level, grid, recipe, have, most) != null;
        }
        if (!any)
            turn.nextLook = now + LOOK_AGAIN_TICKS;
    }

    /** For a controller that does one recipe at a time: the batch to do next of those that {@code can} be done, claimed for it; null if there is none. */
    public @Nullable AssemblyOrder next(Level level, AssemblyRecipes machine, Predicate<AssemblyRecipe> can, long most, Object controller) {
        IGrid grid = activeGrid();
        long now = level.getGameTime();
        if (grid == null)
            return null;
        List<AssemblyRecipe> recipes = made(machine);
        for (AssemblyOrder order : orders) {
            AssemblyRecipe recipe = order.ready() <= 0 ? null : order.recipe(level);
            if (recipe != null && recipes.stream().anyMatch(r -> r.id().equals(order.id)) && can.test(recipe) && order.claim(controller, now))
                return order;
        }
        Turn turn = turns.computeIfAbsent(machine, m -> new Turn());
        if (!working || now < turn.nextLook)
            return null;
        Map<AEKey, Long> have = null;
        for (int i = 1; i <= recipes.size(); i++) {
            int at = (turn.last + i) % recipes.size();
            AssemblyRecipe recipe = recipes.get(at);
            if (!can.test(recipe) || has(recipe))
                continue;
            if (have == null)
                have = available(grid);
            AssemblyOrder order = draw(level, grid, recipe, have, most);
            if (order != null) {
                turn.last = at;
                order.claim(controller, now);
                return order;
            }
        }
        turn.nextLook = now + LOOK_AGAIN_TICKS;
        return null;
    }

    /** A marked recipe that {@code cannot} be done yet, for a controller to show; nothing is drawn for it. */
    public @Nullable AssemblyOrder waiting(Level level, AssemblyRecipes machine, Predicate<AssemblyRecipe> cannot) {
        if (activeGrid() != null && working)
            for (AssemblyRecipe recipe : made(machine))
                if (cannot.test(recipe))
                    return order(level, recipe, 1, Map.of());
        return null;
    }

    /** Whether a batch of it is still here, or its products are, for want of room in the network. */
    private boolean has(AssemblyRecipe recipe) {
        for (AssemblyOrder order : orders)
            if (!order.finished() && order.id.equals(recipe.id()))
                return true;
        return false;
    }

    /** What the network has of the marked things. */
    private Map<AEKey, Long> available(IGrid grid) {
        Map<AEKey, Long> amounts = marked();
        var storage = grid.getStorageService().getInventory();
        IActionSource by = IActionSource.ofMachine(this);
        amounts.replaceAll((key, amount) -> storage.extract(key, amount, Actionable.SIMULATE, by));
        amounts.values().removeIf(amount -> amount <= 0);
        return amounts;
    }

    private AssemblyOrder order(Level level, AssemblyRecipe recipe, long runs, Map<AEKey, Long> materials) {
        AssemblyOrder order = new AssemblyOrder(recipe.id(), this, runs, materials);
        order.know(level, recipe);
        return order;
    }

    /** Takes a batch of up to {@code most} runs out of the network, and out of {@code have}; null if there is not enough for one. */
    private @Nullable AssemblyOrder draw(Level level, IGrid grid, AssemblyRecipe recipe, Map<AEKey, Long> have, long most) {
        long runs = recipe.most(have, most);
        AssemblyOrder order = null;
        Map<AEKey, Long> used = Map.of();
        while (runs > 0) {
            used = recipe.usedUp(have, runs);
            AssemblyOrder batch = order(level, recipe, runs, used);
            if (batch.countable(recipe, runs)) {
                order = batch;
                break;
            }
            runs /= 2;
        }
        if (order == null)
            return null;
        var storage = grid.getStorageService().getInventory();
        IActionSource by = IActionSource.ofMachine(this);
        Map<AEKey, Long> got = new HashMap<>();
        used.forEach((key, amount) -> got.put(key, storage.extract(key, amount, Actionable.MODULATE, by)));
        orders.add(order);
        saveChanges();
        if (!got.equals(used)) {
            // the network gave less than it had said: all of it back
            got.values().removeIf(amount -> amount <= 0);
            order.undelivered.putAll(got);
            return null;
        }
        order.runs = order.left = runs;
        used.forEach((key, amount) -> have.computeIfPresent(key, (k, had) -> had > amount ? had - amount : null));
        return order;
    }

    // ── saving ──

    @Override
    public void saveAdditional(CompoundTag output, HolderLookup.Provider registries) {
        super.saveAdditional(output, registries);
        writeSettings(output, registries);
    }

    @Override
    public void loadTag(CompoundTag input, HolderLookup.Provider registries) {
        super.loadTag(input, registries);
        readSettings(input, registries);
    }

    private void writeSettings(CompoundTag output, HolderLookup.Provider registries) {
        marks.writeToChildTag(output, "marks", registries);
        output.putString("autoPull", autoPull.name());
        output.putBoolean("working", working);
        output.putInt("circuit", circuit);
    }

    private void readSettings(CompoundTag input, HolderLookup.Provider registries) {
        marks.readFromChildTag(input, "marks", registries);
        autoPull = AutoPull.OFF;
        for (AutoPull mode : AutoPull.values())
            if (mode.name().equals(input.getString("autoPull")))
                autoPull = mode;
        working = !input.contains("working") || input.getBoolean("working");
        circuit = input.getInt("circuit");
        pulled = List.of();
        forget();
    }

    // ── memory card: everything the player set ──

    private static final String SETTINGS = LuminaMultiBlock.MODID + ":stock_assembly";

    @Override
    public void exportSettings(SettingsFrom mode, DataComponentMap.Builder output, @Nullable Player player) {
        super.exportSettings(mode, output, player);
        if (mode != SettingsFrom.MEMORY_CARD || level == null)
            return;
        CompoundTag settings = new CompoundTag();
        writeSettings(settings, level.registryAccess());
        output.set(AEComponents.EXPORTED_SETTINGS, Map.of(SETTINGS, settings.toString()));
    }

    @Override
    public void importSettings(SettingsFrom mode, DataComponentMap input, @Nullable Player player) {
        super.importSettings(mode, input, player);
        var settings = input.get(AEComponents.EXPORTED_SETTINGS);
        if (level == null || settings == null || !settings.containsKey(SETTINGS))
            return;
        try {
            readSettings(TagParser.parseTag(settings.get(SETTINGS)), level.registryAccess());
            saveChanges();
        } catch (CommandSyntaxException e) {
            LuminaMultiBlock.LOGGER.warn("A memory card has unreadable stock assembly settings", e);
        }
    }
}
