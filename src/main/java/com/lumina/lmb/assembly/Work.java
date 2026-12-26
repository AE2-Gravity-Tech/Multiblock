package com.lumina.lmb.assembly;

import java.util.ArrayList;
import java.util.List;

import appeng.api.stacks.AmountFormat;
import appeng.api.stacks.GenericStack;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

/** What a multiblock machine is making, in the amounts it really runs; for its controller to show in Jade and the like. */
public record Work(List<GenericStack> outputs) {
    public static final Component TITLE = Component.translatable("lumina_multiblock.tooltip.work");

    /** One list of all they make. */
    public static ListTag write(List<Work> works, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Work work : works)
            work.outputs.forEach(stack -> list.add(GenericStack.writeTag(registries, stack)));
        return list;
    }

    public static List<GenericStack> read(ListTag list, HolderLookup.Provider registries) {
        List<GenericStack> stacks = new ArrayList<>();
        for (Tag tag : list) {
            GenericStack stack = GenericStack.readTag(registries, (CompoundTag) tag);
            if (stack != null)
                stacks.add(stack);
        }
        return stacks;
    }

    /** Short, as in a slot: they can be trillions. */
    public static Component line(GenericStack stack) {
        return Component.literal(stack.what().formatAmount(stack.amount(), AmountFormat.SLOT) + " ").append(stack.what().getDisplayName());
    }
}
