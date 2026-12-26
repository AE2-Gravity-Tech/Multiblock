package com.lumina.lmb.assembly;

import appeng.menu.guisync.PacketWritable;

import net.minecraft.network.RegistryFriendlyByteBuf;

/**
 * How an {@link OrderMachineBlockEntity} is doing, for its screen; what it is making is {@link Work}.
 *
 * @param working how many recipes are running, of the {@code lines} that can at once
 */
public record MachineStatus(State state, int working, int lines, long energyPerTick) implements PacketWritable {
    public enum State {
        UNFORMED,
        /** no assembly of the machine is on a running ME network */
        UNCONNECTED,
        IDLE,
        /** what was made has no room in the network */
        FULL,
        /** it gets less than it could use, so it is slower */
        LOW_POWER,
        RUNNING
    }

    public static final MachineStatus NONE = new MachineStatus(State.UNFORMED, 0, 1, 0);

    /** Read by AE2's {@link appeng.menu.guisync.GuiSync}. */
    public MachineStatus(RegistryFriendlyByteBuf data) {
        this(data.readEnum(State.class), data.readVarInt(), data.readVarInt(), data.readVarLong());
    }

    @Override
    public void writeToPacket(RegistryFriendlyByteBuf data) {
        data.writeEnum(state);
        data.writeVarInt(working);
        data.writeVarInt(lines);
        data.writeVarLong(energyPerTick);
    }
}
