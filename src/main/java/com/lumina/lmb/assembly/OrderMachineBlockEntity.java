package com.lumina.lmb.assembly;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

import org.jetbrains.annotations.Nullable;

import com.lumina.lmb.api.Multiblocks;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.config.PowerUnits;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.energy.IEnergyStorage;

/**
 * A ready controller for a multiblock machine that gets its work from the pattern and stock assemblies built into it: on each of its
 * lines a run at a time, and never the same recipe on two. A run takes its FE over its time, slower when there is less, and what it
 * makes goes into the assembly's network. The machine has no slots of its own. A machine says in {@link #runOf} what a run is; the FE
 * comes from cables (this answers for the energy capability) or the assembly's network.
 * Its block ticks it with {@link #serverTick}.
 */
public abstract class OrderMachineBlockEntity extends BlockEntity {
    /** How long the screen of the block stays lit after a tick of work: it would flicker between two orders. */
    private static final int LIT_TICKS = 20;

    /** What a run of a recipe takes and makes, over {@code time} ticks. */
    public record Run(List<GenericStack> inputs, List<GenericStack> results, int time, long energy) {
        public Run {
            time = Math.max(1, time);
        }
    }

    /** One recipe at a time. */
    private static final class Line {
        /** the run at work: its recipe, the FE it has got so far and the ticks it took */
        private @Nullable ResourceLocation recipe;
        private long spent;
        private int ran;
        /** the order the run is for; not saved, it is found again */
        private @Nullable AssemblyOrder work;
        /** in the last tick; for show */
        private @Nullable Work shown;
    }

    private final String machineId;
    private final AssemblyRecipes recipes;
    private final Buffer energy = new Buffer();
    private final List<Line> lines = new ArrayList<>();
    private MachineStatus status = MachineStatus.NONE;
    private int litTicks;

    /** @param machineId the id of its structure, as in {@link Assemblies#register}
     *  @param recipes the same as there
     *  @param lines how many recipes at once */
    protected OrderMachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state, String machineId, AssemblyRecipes recipes, int lines) {
        super(type, pos, state);
        this.machineId = machineId;
        this.recipes = recipes;
        for (int i = 0; i < lines; i++)
            this.lines.add(new Line());
    }

    /** Null for another machine's recipe. */
    protected abstract @Nullable Run runOf(AssemblyRecipe recipe);

    /** FE that cables can put in ahead. */
    protected int energyCapacity() {
        return 2_000_000_000;
    }

    /** What a run that is done really made. */
    protected List<GenericStack> made(AssemblyOrder order, Run run, Level level) {
        return run.results();
    }

    /** What of it its controller says it is making. */
    protected List<GenericStack> shown(Run run) {
        return run.results();
    }

    /** Each tick: whether the machine is to look at work. */
    protected void showWorking(ServerLevel level, BlockState state, boolean working) {
    }

    private @Nullable Run runOf(AssemblyOrder order, Level level) {
        AssemblyRecipe of = order.recipe(level);
        return of == null ? null : runOf(of);
    }

    public static void serverTick(Level level, BlockState state, OrderMachineBlockEntity machine) {
        machine.tick((ServerLevel) level, state);
    }

    private void tick(ServerLevel level, BlockState state) {
        status = run(level);
        if (litTicks > 0)
            litTicks--;
        showWorking(level, state, litTicks > 0);
    }

    private MachineStatus run(ServerLevel level) {
        List<AssemblyBlockEntity> assemblies = assemblies(level);
        if (assemblies == null || assemblies.isEmpty()) {
            for (Line line : lines) {
                line.work = null;
                line.shown = null;
            }
            return waiting(assemblies == null ? MachineStatus.State.UNFORMED : MachineStatus.State.UNCONNECTED);
        }
        int working = 0;
        long used = 0;
        boolean low = false;
        for (Line line : lines) {
            Run r = line.work == null || line.work.ready() <= 0 || !assemblies.contains(line.work.home) ? null : runOf(line.work, level);
            if (r == null || !line.work.claim(line, level.getGameTime())) {
                line.work = next(level, assemblies, line);
                r = line.work == null ? null : runOf(line.work, level);
            }
            line.shown = null;
            if (r == null)
                continue;
            if (!line.work.id.equals(line.recipe)) {
                line.recipe = line.work.id;
                line.spent = 0;
                line.ran = 0;
            }
            long most = r.energy() / r.time() + (r.energy() % r.time() == 0 ? 0 : 1);
            long want = Math.max(0, Math.min(most, r.energy() - line.spent));
            long got = want == 0 ? 0 : draw(want, line.work.home);
            line.spent += got;
            if (got > 0 || want == 0) {
                line.ran = Math.min(r.time(), line.ran + 1);
                litTicks = LIT_TICKS;
                setChanged();
            }
            working++;
            used += got;
            low |= got < want;
            line.shown = new Work(shown(r));
            if (line.spent >= r.energy() && line.ran >= r.time()) {
                line.spent = 0;
                line.ran = 0;
                line.work.done(1, made(line.work, r, level));
                // an idle line may just have made the assembly rest, for it found nothing
                if (line.work.home instanceof StockAssemblyBlockEntity stock)
                    stock.lookAgain(recipes);
            }
        }
        if (working == 0)
            return waiting(hasUndelivered(level, assemblies) ? MachineStatus.State.FULL : MachineStatus.State.IDLE);
        return new MachineStatus(low ? MachineStatus.State.LOW_POWER : MachineStatus.State.RUNNING, working, lines.size(), used);
    }

    private MachineStatus waiting(MachineStatus.State state) {
        return new MachineStatus(state, 0, lines.size(), 0);
    }

    /** The recipes at work. */
    public List<Work> works() {
        return lines.stream().map(line -> line.shown).filter(Objects::nonNull).toList();
    }

    /** The assemblies of the machine that are on a running network, the pattern assemblies first; null when it is incomplete. */
    private @Nullable List<AssemblyBlockEntity> assemblies(ServerLevel level) {
        var machine = Multiblocks.at(level, worldPosition);
        if (machine == null || !machine.isFormed() || !machine.definition().id().equals(machineId))
            return null;
        List<AssemblyBlockEntity> found = new ArrayList<>();
        for (String kind : new String[] {AssemblyContent.PATTERN_KIND, AssemblyContent.STOCK_KIND})
            for (long at : machine.members(kind)) {
                BlockPos pos = BlockPos.of(at);
                if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof AssemblyBlockEntity assembly && assembly.activeGrid() != null)
                    found.add(assembly);
            }
        return found;
    }

    private @Nullable AssemblyOrder next(Level level, List<AssemblyBlockEntity> assemblies, Line line) {
        // the recipes of the other lines, also of a run half done that has not found its order again
        Set<ResourceLocation> taken = new HashSet<>();
        for (Line other : lines)
            if (other != line && other.recipe != null && (other.work != null || other.ran > 0))
                taken.add(other.recipe);
        // the run half done goes on, if it can
        for (boolean same : new boolean[] {true, false})
            for (AssemblyBlockEntity assembly : assemblies)
                for (AssemblyOrder order : assembly.orders())
                    if (!order.isStock() && order.ready() > 0 && (!same || order.id.equals(line.recipe)) && !taken.contains(order.id)
                            && runOf(order, level) != null && order.claim(line, level.getGameTime()))
                        return order;
        for (AssemblyBlockEntity assembly : assemblies)
            if (assembly instanceof StockAssemblyBlockEntity stock) {
                AssemblyOrder order = stock.next(level, recipes, r -> !taken.contains(r.id()), 1, line);
                if (order != null)
                    return order;
            }
        return null;
    }

    private boolean hasUndelivered(Level level, List<AssemblyBlockEntity> assemblies) {
        for (AssemblyBlockEntity assembly : assemblies)
            for (AssemblyOrder order : assembly.orders()) {
                Run r = runOf(order, level);
                if (r != null && Stream.concat(r.results().stream(), r.inputs().stream()).anyMatch(out -> order.undelivered(out.what()) > 0))
                    return true;
            }
        return false;
    }

    /** Up to {@code want} FE, from the network of that assembly if there is not enough here. */
    private long draw(long want, AssemblyBlockEntity from) {
        long got = Math.min(want, energy.stored);
        energy.stored -= got;
        IGrid grid = from.activeGrid();
        if (got >= want || grid == null)
            return got;
        AEKey fe = Assemblies.energy();
        if (fe != null)
            got += grid.getStorageService().getInventory().extract(fe, want - got, Actionable.MODULATE, IActionSource.ofMachine(from));
        if (got >= want)
            return got;
        var service = grid.getEnergyService();
        double spare = service.getStoredPower() - service.getMaxStoredPower() / 2;
        double ask = Math.min(PowerUnits.FE.convertTo(PowerUnits.AE, want - got), spare);
        if (ask > 0)
            got += (long) PowerUnits.AE.convertTo(PowerUnits.FE, service.extractAEPower(ask, Actionable.MODULATE, PowerMultiplier.ONE));
        return Math.min(want, got);
    }

    public IEnergyStorage getEnergy() {
        return energy;
    }

    public MachineStatus status() {
        return status;
    }

    // ── saving ──

    @Override
    protected void saveAdditional(CompoundTag output) {
        super.saveAdditional(output);
        output.putLong("energy", energy.stored);
        ListTag all = new ListTag();
        for (Line line : lines) {
            CompoundTag tag = new CompoundTag();
            if (line.recipe != null)
                tag.putString("recipe", line.recipe.toString());
            tag.putLong("spent", line.spent);
            tag.putInt("ran", line.ran);
            all.add(tag);
        }
        output.put("lines", all);
    }

    @Override
    public void load(CompoundTag input) {
        super.load(input);
        energy.stored = Math.max(0, input.getLong("energy"));
        ListTag all = input.getList("lines", Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(lines.size(), all.size()); i++) {
            CompoundTag tag = all.getCompound(i);
            Line line = lines.get(i);
            line.recipe = tag.contains("recipe") ? ResourceLocation.tryParse(tag.getString("recipe")) : null;
            line.spent = Math.max(0, tag.getLong("spent"));
            line.ran = Math.max(0, tag.getInt("ran"));
        }
    }

    // 1.20.1: the block entity answers for its capabilities
    @Override
    public <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(net.minecraftforge.common.capabilities.Capability<T> cap,
                                                                            @Nullable net.minecraft.core.Direction side) {
        if (cap == net.minecraftforge.common.capabilities.ForgeCapabilities.ENERGY)
            return net.minecraftforge.common.util.LazyOptional.of(this::getEnergy).cast();
        return super.getCapability(cap, side);
    }

    /** FE in from cables, none out. */
    private final class Buffer implements IEnergyStorage {
        long stored;

        @Override
        public int receiveEnergy(int toReceive, boolean simulate) {
            int got = (int) Math.max(0, Math.min(toReceive, energyCapacity() - stored));
            if (got > 0 && !simulate) {
                stored += got;
                setChanged();
            }
            return got;
        }

        @Override
        public int extractEnergy(int amount, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored() {
            return (int) Math.min(stored, Integer.MAX_VALUE);
        }

        @Override
        public int getMaxEnergyStored() {
            return energyCapacity();
        }

        @Override
        public boolean canExtract() {
            return false;
        }

        @Override
        public boolean canReceive() {
            return true;
        }
    }
}
