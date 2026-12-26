package com.lumina.lmb.compat;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** A recipe's circuit ({@link com.lumina.lmb.assembly.AssemblyRecipe#circuit}) in JEI, EMI and screens: just its number, on a dark plate. */
public final class CircuitNumber {
    private static final int PLATE = 0xFF413F54, NUMBER = 0xFFFFB84D;

    private CircuitNumber() {
    }

    /** In the 16x16 at x, y; nothing for 0, no circuit. */
    public static void draw(GuiGraphics g, int x, int y, int number) {
        if (number <= 0)
            return;
        g.fill(x, y + 2, x + 16, y + 14, PLATE);
        Font font = Minecraft.getInstance().font;
        String text = Integer.toString(number);
        int width = font.width(text) - 1;       // without the space after the last figure
        float scale = Math.min(1f, 14f / width);
        g.pose().pushPose();
        g.pose().translate(x + 8 - width * scale / 2, y + 8 - 3.5f * scale, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, text, 0, 0, NUMBER, false);
        g.pose().popPose();
    }

    /** What it says on a recipe page. */
    public static List<Component> tooltip(int number) {
        return List.of(Component.translatable("lumina_multiblock.recipe.circuit", number),
                Component.translatable("lumina_multiblock.recipe.circuit.hint").withStyle(ChatFormatting.GRAY));
    }
}
