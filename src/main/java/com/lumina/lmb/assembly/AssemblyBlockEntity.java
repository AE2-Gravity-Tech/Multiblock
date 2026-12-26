package com.lumina.lmb.assembly;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import com.lumina.lmb.api.Multiblocks;

import appeng.api.networking.GridFlags;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.blockentity.grid.AENetworkedBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What the pattern assembly and the stock assembly share: each is built into a machine ({@link Assemblies}) and keeps orders,
 * materials and all, that the controllers read here and work on.
 */
public abstract class AssemblyBlockEntity extends AENetworkedBlockEntity {
    private static final int LOOK_EVERY_TICKS = 10;

    final List<AssemblyOrder> orders = new ArrayList<>();
    /** the kinds of complete machines it is part of, as last looked */
    Set<AssemblyRecipes> machines = Set.of();
    private @Nullable RecipeManager recipes;
    private final PartLinks links = new PartLinks();

    AssemblyBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        // dense: the other parts of its machine may get theirs through it
        getMainNode().setFlags(GridFlags.REQUIRE_CHANNEL, GridFlags.DENSE_CAPACITY);
    }

    void tick(Level level) {
        tidyOrders(level);
        if ((level.getGameTime() + worldPosition.asLong()) % LOOK_EVERY_TICKS != 0)
            return;
        if (level instanceof ServerLevel server)
            links.update(server, worldPosition, getMainNode().getNode());
        Set<AssemblyRecipes> now = findMachines();
        boolean changed = !now.equals(machines) || recipes != level.getRecipeManager();
        machines = now;
        recipes = level.getRecipeManager();
        looked(changed);
    }

    /** Several times a second; {@code changed}: it is in other machines than before, or the recipes are new. */
    abstract void looked(boolean changed);

    /** The kinds of complete machines that have this in them. */
    Set<AssemblyRecipes> findMachines() {
        Set<AssemblyRecipes> found = new LinkedHashSet<>();
        if (level instanceof ServerLevel server)
            for (var machine : Multiblocks.owners(server, worldPosition)) {
                AssemblyRecipes recipes = machine.isFormed() ? Assemblies.of(machine.definition().id()) : null;
                if (recipes != null)
                    found.add(recipes);
            }
        return found;
    }

    public boolean isAttached() {
        return !machines.isEmpty();
    }

    public @Nullable IGrid activeGrid() {
        return getMainNode().isActive() ? getMainNode().getGrid() : null;
    }

    // ── orders ──

    public List<AssemblyOrder> orders() {
        return orders;
    }

    /** For the screen, the most first. */
    public AssemblyContents contents() {
        Map<AEKey, Long> materials = new HashMap<>(), returning = new HashMap<>();
        for (AssemblyOrder order : orders) {
            order.addMaterials(materials);
            order.undelivered.forEach((key, amount) -> AssemblyOrder.add(returning, key, amount));
        }
        return new AssemblyContents(sorted(materials), sorted(returning));
    }

    private static List<GenericStack> sorted(Map<AEKey, Long> amounts) {
        return amounts.entrySet().stream().map(e -> new GenericStack(e.getKey(), e.getValue()))
                .sorted(Comparator.comparingLong(GenericStack::amount).reversed().thenComparing(s -> s.what().getId())).toList();
    }

    private void tidyOrders(Level level) {
        IGrid grid = activeGrid();
        if (orders.isEmpty() || grid == null)
            return;
        for (AssemblyOrder order : orders) {
            if (order.left > 0 && order.recipe(level) == null)
                order.giveUp();     // a reload took the recipe away
            if (!order.undelivered.isEmpty()) {
                order.deliver(grid.getStorageService().getInventory(), IActionSource.ofMachine(this));
                saveChanges();
            }
        }
        if (orders.removeIf(AssemblyOrder::finished))
            saveChanges();
    }

    /** What the orders hold, in one item if there is one for that: it can be far more than a chunk could take. */
    void dropContents(ServerLevel level, BlockPos pos) {
        Map<AEKey, BigInteger> held = new HashMap<>();
        for (AssemblyOrder order : orders) {
            order.giveUp();
            order.undelivered.forEach((key, amount) -> held.merge(key, BigInteger.valueOf(amount), BigInteger::add));
        }
        orders.clear();
        if (held.isEmpty())
            return;
        if (Assemblies.recovery() != null) {
            Block.popResource(level, pos, Assemblies.recovery().apply(level.getServer(), held));
            return;
        }
        List<ItemStack> drops = new ArrayList<>();
        held.forEach((key, amount) -> key.addDrops(amount.min(BigInteger.valueOf(Long.MAX_VALUE)).longValue(), drops, level, pos));
        drops.forEach(stack -> Block.popResource(level, pos, stack));
    }

    // ── saving ──

    @Override
    public void saveAdditional(CompoundTag output, HolderLookup.Provider registries) {
        super.saveAdditional(output, registries);
        ListTag list = new ListTag();
        for (AssemblyOrder order : orders)
            list.add(order.save(registries));
        output.put("orders", list);
    }

    @Override
    public void loadTag(CompoundTag input, HolderLookup.Provider registries) {
        super.loadTag(input, registries);
        orders.clear();
        for (Tag entry : input.getList("orders", Tag.TAG_COMPOUND)) {
            AssemblyOrder order = AssemblyOrder.load(this, (CompoundTag) entry, registries);
            if (order != null)
                orders.add(order);
        }
    }
}
