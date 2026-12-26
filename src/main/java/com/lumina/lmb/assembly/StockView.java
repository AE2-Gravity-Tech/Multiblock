package com.lumina.lmb.assembly;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import appeng.api.stacks.GenericStack;
import appeng.menu.guisync.PacketWritable;

import net.minecraft.network.RegistryFriendlyByteBuf;

/** For the stock assembly's screen: what is marked in each slot (null for nothing), with the network's stock of it as the amount. */
public record StockView(List<@Nullable GenericStack> slots) implements PacketWritable {
    public static final StockView EMPTY = new StockView(List.of());

    /** Read by AE2's {@link appeng.menu.guisync.GuiSync}. */
    public StockView(RegistryFriendlyByteBuf data) {
        this(read(data));
    }

    private static List<@Nullable GenericStack> read(RegistryFriendlyByteBuf data) {
        List<@Nullable GenericStack> stacks = new ArrayList<>();
        for (int i = data.readVarInt(); i > 0; i--)
            stacks.add(GenericStack.readBuffer(data));
        return stacks;
    }

    @Override
    public void writeToPacket(RegistryFriendlyByteBuf data) {
        data.writeVarInt(slots.size());
        for (GenericStack stack : slots)
            GenericStack.writeBuffer(stack, data);
    }

    public @Nullable GenericStack slot(int slot) {
        return slot < slots.size() ? slots.get(slot) : null;
    }
}
