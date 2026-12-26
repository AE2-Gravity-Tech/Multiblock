package com.lumina.lmb.assembly;

import java.util.ArrayList;
import java.util.List;

import appeng.api.stacks.GenericStack;
import appeng.menu.guisync.PacketWritable;

import net.minecraft.network.FriendlyByteBuf;

/** What a pattern assembly holds, for its screen: the materials still to be used, and what is to go into the network. */
public record AssemblyContents(List<GenericStack> materials, List<GenericStack> returning) implements PacketWritable {
    public static final AssemblyContents EMPTY = new AssemblyContents(List.of(), List.of());

    /** Read by AE2's {@link appeng.menu.guisync.GuiSync}. */
    public AssemblyContents(FriendlyByteBuf data) {
        this(read(data), read(data));
    }

    private static List<GenericStack> read(FriendlyByteBuf data) {
        List<GenericStack> stacks = new ArrayList<>();
        for (int i = data.readVarInt(); i > 0; i--)
            stacks.add(GenericStack.readBuffer(data));
        return stacks;
    }

    @Override
    public void writeToPacket(FriendlyByteBuf data) {
        for (List<GenericStack> stacks : List.of(materials, returning)) {
            data.writeVarInt(stacks.size());
            for (GenericStack stack : stacks)
                GenericStack.writeBuffer(stack, data);
        }
    }
}
