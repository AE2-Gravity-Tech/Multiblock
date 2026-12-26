package com.lumina.lmb.assembly;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.implementations.blockentities.PatternContainerGroup;
import appeng.api.inventories.InternalInventory;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.helpers.patternprovider.PatternContainer;
import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.InternalInventoryHost;
import appeng.util.inv.filter.IAEItemFilter;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 樣板總成: the own pattern provider of a multiblock machine, built in instead of one of its blocks. Its patterns are offered to the ME
 * network it is cabled to while a machine it is part of is complete. What the network sends for them is kept here as orders,
 * materials and all; the controllers read them here and do the work, so any number of machines built round it work on the same
 * orders. A pattern the machine has no recipe for is not offered.
 */
public class PatternAssemblyBlockEntity extends AssemblyBlockEntity implements InternalInventoryHost, ICraftingProvider, PatternContainer {
    public static final int SLOTS = 36;
    /** Different orders kept; more of one that is kept always fits. */
    private static final int MAX_ORDERS = 64;

    private final AppEngInternalInventory patterns = new AppEngInternalInventory(this, SLOTS, 1);
    /** null = to be read from the slots again */
    private @Nullable List<IPatternDetails> offered;
    /** a bit for each slot with a pattern the machine cannot make */
    private long unknown;

    public PatternAssemblyBlockEntity(BlockPos pos, BlockState state) {
        super(AssemblyContent.PATTERN_ENTITY.get(), pos, state);
        getMainNode().addService(ICraftingProvider.class, this);
        getMainNode().setVisualRepresentation(AssemblyContent.PATTERN.get());
        patterns.setFilter(new IAEItemFilter() {
            @Override
            public boolean allowInsert(InternalInventory inv, int slot, ItemStack stack) {
                return PatternDetailsHelper.isEncodedPattern(stack);
            }
        });
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, PatternAssemblyBlockEntity assembly) {
        assembly.tick(level);
    }

    @Override
    void looked(boolean changed) {
        if (changed)
            patternsChanged();
    }

    public InternalInventory getPatterns() {
        return patterns;
    }

    public long unknownPatterns() {
        read();
        return unknown;
    }

    // ── crafting provider ──

    @Override
    public List<IPatternDetails> getAvailablePatterns() {
        return isAttached() ? read() : List.of();
    }

    private List<IPatternDetails> read() {
        if (offered == null) {
            List<IPatternDetails> list = new ArrayList<>();
            unknown = 0;
            for (int i = 0; level != null && i < SLOTS; i++) {
                ItemStack stack = patterns.getStackInSlot(i);
                if (stack.isEmpty())
                    continue;
                IPatternDetails pattern = PatternDetailsHelper.decodePattern(stack, level);
                if (pattern != null && hasRecipe(level, pattern))
                    list.add(pattern);
                else
                    unknown |= 1L << i;
            }
            offered = list;
        }
        return offered;
    }

    private boolean hasRecipe(Level level, IPatternDetails pattern) {
        KeyCounter inputs = new KeyCounter();
        for (var input : pattern.getInputs()) {
            var first = input.getPossibleInputs()[0];
            inputs.add(first.what(), first.amount() * input.getMultiplier());
        }
        Map<AEKey, Long> pushed = sum(new KeyCounter[] {inputs});
        for (AssemblyRecipes machine : machines.isEmpty() ? Assemblies.all() : machines)
            if (machine.match(level, pattern.getOutputs(), pushed, null, null) != null)
                return true;
        return false;
    }

    /** The amounts by key; the same key in several places is added up. */
    private static Map<AEKey, Long> sum(KeyCounter[] counters) {
        Map<AEKey, Long> all = new LinkedHashMap<>();
        for (KeyCounter counter : counters)
            for (var entry : counter)
                if (entry.getLongValue() > 0)
                    all.merge(entry.getKey(), entry.getLongValue(), Long::sum);
        return all;
    }

    @Override
    public boolean pushPattern(IPatternDetails pattern, KeyCounter[] inputs) {
        return pushCopies(pattern, inputs, 1);
    }

    /** That many copies at once, {@code oneCopy} the inputs of one. All or nothing. */
    public boolean pushCopies(IPatternDetails pattern, KeyCounter[] oneCopy, long copies) {
        IGrid grid = activeGrid();
        if (grid == null || copies <= 0 || level == null)
            return false;
        Map<AEKey, Long> pushed = sum(oneCopy);
        for (AssemblyRecipes machine : findMachines()) {
            var match = machine.match(level, pattern.getOutputs(), pushed, grid.getStorageService().getInventory(), IActionSource.ofMachine(this));
            if (match != null)
                return keep(match, pushed, copies);
        }
        return false;
    }

    /** Adds that many copies to an order like it, or keeps it as a new one; what a copy does not use up is to go back. False if there is no room. */
    private boolean keep(AssemblyRecipes.Match match, Map<AEKey, Long> pushed, long copies) {
        AssemblyOrder order = new AssemblyOrder(match.recipe().id(), this, match.runs(), match.used());
        AssemblyOrder waiting = null;
        for (AssemblyOrder other : orders)
            if (other.left > 0 && other.sameAs(order))
                waiting = other;
        if (waiting == null && isBusy())
            return false;
        long before = waiting == null ? 0 : waiting.runs;
        if (copies > (Long.MAX_VALUE - before) / match.runs() || !order.countable(match.recipe(), before + copies * match.runs()))
            return false;
        if (waiting == null)
            orders.add(waiting = order);
        waiting.runs += copies * match.runs();
        waiting.left += copies * match.runs();
        for (var entry : pushed.entrySet()) {
            long back = (entry.getValue() - match.used().getOrDefault(entry.getKey(), 0L)) * copies;
            if (back > 0)
                waiting.undelivered.merge(entry.getKey(), back, Math::addExact);
        }
        saveChanges();
        return true;
    }

    @Override
    public boolean isBusy() {
        return orders.size() >= MAX_ORDERS;
    }

    /** The player's button: nothing kept here is made any more, and all materials go back. */
    public void returnMaterials() {
        orders.forEach(AssemblyOrder::giveUp);
        saveChanges();
    }

    private void patternsChanged() {
        offered = null;
        ICraftingProvider.requestUpdate(getMainNode());
    }

    // ── AE2's pattern access terminal ──

    @Override
    public @Nullable IGrid getGrid() {
        return getMainNode().getGrid();
    }

    @Override
    public InternalInventory getTerminalPatternInventory() {
        return patterns;
    }

    @Override
    public PatternContainerGroup getTerminalGroup() {
        return new PatternContainerGroup(AEItemKey.of(AssemblyContent.PATTERN.get()),
                hasCustomName() ? getCustomName() : AssemblyContent.PATTERN.get().getName(), List.of());
    }

    // ── slots ──

    @Override
    public void saveChangedInventory(AppEngInternalInventory inv) {
        saveChanges();
    }

    @Override
    public void onChangeInventory(AppEngInternalInventory inv, int slot) {
        if (!isClientSide())
            patternsChanged();
    }

    @Override
    public boolean isClientSide() {
        return level != null && level.isClientSide();
    }

    @Override
    void dropContents(ServerLevel level, BlockPos pos) {
        super.dropContents(level, pos);
        for (ItemStack stack : patterns)
            if (!stack.isEmpty())
                Block.popResource(level, pos, stack);
        patterns.clear();
    }

    @Override
    public void saveAdditional(CompoundTag output, HolderLookup.Provider registries) {
        super.saveAdditional(output, registries);
        patterns.writeToNBT(output, "patterns", registries);
    }

    @Override
    public void loadTag(CompoundTag input, HolderLookup.Provider registries) {
        super.loadTag(input, registries);
        patterns.readFromNBT(input, "patterns", registries);
        offered = null;
    }
}
