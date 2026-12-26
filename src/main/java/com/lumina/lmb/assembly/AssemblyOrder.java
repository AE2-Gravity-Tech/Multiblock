package com.lumina.lmb.assembly;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.storage.MEStorage;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;

/**
 * An order for a machine: runs of one recipe, all from copies of the same pattern (or a batch the stock assembly drew). It is kept in
 * the assembly it came through, and any machine built onto that one that has the recipe works on it. Its materials are out of the
 * network from the start, so the order carries them, and what was made until the network has room for it.
 */
public final class AssemblyOrder {
    /** of the recipe */
    public final ResourceLocation id;
    /** where it is kept; it is paid from, and its products go into, that one's network */
    public final AssemblyBlockEntity home;
    /** runs in one copy of the pattern (a pattern may be a multiple of the recipe), and what a copy uses up */
    private final long copyRuns;
    private final Map<AEKey, Long> copyMaterials;
    /** runs ordered in all, and still to do */
    long runs, left;
    /** made, but not in the network yet */
    final Map<AEKey, Long> undelivered = new LinkedHashMap<>();

    private @Nullable AssemblyRecipe recipe;
    private @Nullable RecipeManager from;
    /** the controller at work on it, and when it last was: a run may take time, and no two are to make the same; not saved */
    private @Nullable Object worker;
    private long workedAt;

    AssemblyOrder(ResourceLocation id, AssemblyBlockEntity home, long copyRuns, Map<AEKey, Long> copyMaterials) {
        this.id = id;
        this.home = home;
        this.copyRuns = copyRuns;
        this.copyMaterials = copyMaterials;
    }

    boolean sameAs(AssemblyOrder other) {
        return id.equals(other.id) && copyRuns == other.copyRuns && copyMaterials.equals(other.copyMaterials);
    }

    /** Whether all amounts of that many runs can be counted. */
    boolean countable(AssemblyRecipe r, long runs) {
        for (GenericStack out : r.outputs())
            if (!fits(out.amount(), runs))
                return false;
        for (long amount : copyMaterials.values())
            if (!fits(amount, runs / copyRuns))
                return false;
        for (long amount : r.perRun())
            if (!fits(amount, runs))
                return false;
        return true;
    }

    private static boolean fits(long amount, long times) {
        return amount <= 0 || times <= Long.MAX_VALUE / amount;
    }

    /** Null when no machine has it any more. */
    public @Nullable AssemblyRecipe recipe(Level level) {
        if (from != level.getRecipeManager())
            know(level, Assemblies.find(level, id));
        return recipe;
    }

    /** Its recipe, for one who has it at hand: looking for it goes through all of them. */
    void know(Level level, @Nullable AssemblyRecipe recipe) {
        from = level.getRecipeManager();
        this.recipe = recipe;
    }

    /** What a run makes; nothing when the recipe is gone. */
    public List<GenericStack> outputs(Level level) {
        AssemblyRecipe r = recipe(level);
        return r == null ? List.of() : r.outputs();
    }

    // ── for the controllers ──

    /** Runs still to do. */
    public long left() {
        return left;
    }

    /** Runs that can be done now: none while something made or given back has no room in the network. */
    public long ready() {
        return undelivered.isEmpty() && !home.isRemoved() ? left : 0;
    }

    /** What the next {@code n} runs, no more than {@link #left}, use up. */
    public List<GenericStack> materials(long n) {
        List<GenericStack> used = new ArrayList<>();
        copyMaterials.forEach((key, amount) -> {
            long total = materials(amount, left) - materials(amount, left - n);
            if (total > 0)
                used.add(new GenericStack(key, total));
        });
        return used;
    }

    /** Whether there is still anything to do, now or later. */
    public boolean goesOn() {
        return left > 0 && !home.isRemoved();
    }

    /** Not ordered by the network but drawn by a stock assembly: ordered work comes first. */
    public boolean isStock() {
        return home instanceof StockAssemblyBlockEntity;
    }

    /** For a controller that begins, or goes on with, a run of this that takes time; false while another one is at it. */
    public boolean claim(Object by, long now) {
        if (worker != null && worker != by && Math.abs(now - workedAt) <= 2)
            return false;
        worker = by;
        workedAt = now;
        return true;
    }

    /** That many runs, no more than {@link #ready}, are done: what they made goes into the network, or waits for room in it. */
    public void done(long n, List<GenericStack> outputs) {
        left -= n;
        for (GenericStack out : outputs)
            undelivered.merge(out.what(), out.amount() * n, Math::addExact);
        IGrid grid = home.activeGrid();
        if (grid != null)
            deliver(grid.getStorageService().getInventory(), IActionSource.ofMachine(home));
        home.saveChanges();
    }

    /** Made or given back, and not in the network yet. */
    public long undelivered(AEKey key) {
        return undelivered.getOrDefault(key, 0L);
    }

    // ── ending it ──

    /** Ends it early: the materials of the runs not done are to go back. */
    void giveUp() {
        giveUp(left);
    }

    /** That many runs are not to be done: their materials are to go back. */
    public void giveUp(long unwanted) {
        for (var entry : copyMaterials.entrySet()) {
            long back = materials(entry.getValue(), left) - materials(entry.getValue(), left - unwanted);
            if (back > 0)
                undelivered.merge(entry.getKey(), back, Math::addExact);
        }
        left -= unwanted;
        runs -= unwanted;
    }

    /** Adds the materials it still holds. */
    void addMaterials(Map<AEKey, Long> to) {
        copyMaterials.forEach((key, amount) -> add(to, key, materials(amount, left)));
    }

    /** Totals of several orders, for show: no more than can be counted. */
    static void add(Map<AEKey, Long> to, AEKey key, long amount) {
        if (amount > 0)
            to.merge(key, amount, (a, b) -> a > Long.MAX_VALUE - b ? Long.MAX_VALUE : a + b);
    }

    private long materials(long inACopy, long runs) {
        return BigInteger.valueOf(inACopy).multiply(BigInteger.valueOf(runs)).divide(BigInteger.valueOf(copyRuns)).longValueExact();
    }

    /** Into the network with what was made, as far as it takes it. */
    void deliver(MEStorage storage, IActionSource by) {
        for (var all = undelivered.entrySet().iterator(); all.hasNext(); ) {
            var entry = all.next();
            long rest = entry.getValue() - storage.insert(entry.getKey(), entry.getValue(), Actionable.MODULATE, by);
            if (rest <= 0)
                all.remove();
            else
                entry.setValue(rest);
        }
    }

    boolean finished() {
        return left <= 0 && undelivered.isEmpty();
    }

    CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putString("recipe", id.toString());
        tag.putLong("copyRuns", copyRuns);
        tag.putLong("runs", runs);
        tag.putLong("left", left);
        tag.put("materials", stacks(copyMaterials, registries));
        tag.put("undelivered", stacks(undelivered, registries));
        return tag;
    }

    static @Nullable AssemblyOrder load(AssemblyBlockEntity home, CompoundTag tag, HolderLookup.Provider registries) {
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("recipe"));
        if (id == null || tag.getLong("copyRuns") <= 0)
            return null;
        Map<AEKey, Long> materials = new LinkedHashMap<>();
        read(tag.getList("materials", Tag.TAG_COMPOUND), materials, registries);
        AssemblyOrder order = new AssemblyOrder(id, home, tag.getLong("copyRuns"), materials);
        order.runs = tag.getLong("runs");
        order.left = tag.getLong("left");
        read(tag.getList("undelivered", Tag.TAG_COMPOUND), order.undelivered, registries);
        return order;
    }

    private static ListTag stacks(Map<AEKey, Long> amounts, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        amounts.forEach((key, amount) -> list.add(GenericStack.writeTag(registries, new GenericStack(key, amount))));
        return list;
    }

    private static void read(ListTag list, Map<AEKey, Long> into, HolderLookup.Provider registries) {
        for (Tag entry : list) {
            GenericStack stack = GenericStack.readTag(registries, (CompoundTag) entry);
            if (stack != null)      // the thing's mod is gone
                into.merge(stack.what(), stack.amount(), Long::sum);
        }
    }
}
