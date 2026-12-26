package com.lumina.lmb.client;

import java.util.ArrayList;
import java.util.List;

import com.lumina.lmb.LuminaMultiBlock;
import com.lumina.lmb.assembly.PatternAssemblyMenu;

import appeng.api.client.AEKeyRendering;
import appeng.api.stacks.AmountFormat;
import appeng.api.stacks.GenericStack;
import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.me.common.StackSizeRenderer;
import appeng.client.gui.style.Blitter;
import appeng.client.gui.style.ScreenStyle;
import appeng.menu.SlotSemantics;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * The pattern assembly's GUI. Background: assets/lumina_multiblock/textures/gui/pattern_assembly.png (made by
 * tools/large_factory_gui_texture.py); positions: assets/ae2/screens/lmb_pattern_assembly.json. A pattern the
 * machine has no recipe for wears a triangle, and its tooltip says so. At the right, what the assembly holds: the
 * materials of its orders, with a button to give them back, and what waits to go into the network.
 */
public class PatternAssemblyScreen extends AEBaseScreen<PatternAssemblyMenu> {
    private static final int TEXT = 0xFF413F54, WARN = 0xFF8A3E00, HANDLE = 0xFF878FA5;
    /** the two lists at the right: the materials above, what goes back to the network below */
    private static final int COLUMNS = 4, ROWS = 4, LIST_X = 185, BAR_X = 261, BAR_H = 71;
    private static final int[] LIST_Y = {18, 109};
    private static final int BUTTON_X = 254, BUTTON_Y = 4, BUTTON = 11;
    private static final Blitter TRIANGLE = Blitter.texture(
            ResourceLocation.fromNamespaceAndPath(LuminaMultiBlock.MODID, "textures/gui/pattern_assembly.png"), 512, 256).src(0, 200, 13, 7);
    private static final Blitter SHEET = Blitter.texture(ResourceLocation.fromNamespaceAndPath(LuminaMultiBlock.MODID, "textures/gui/pattern_assembly.png"), 512, 256);

    private final int[] scroll = new int[2];

    public PatternAssemblyScreen(PatternAssemblyMenu menu, Inventory playerInventory, Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);
    }

    /** No buttons, so not the empty bar's edge either. */
    @Override
    protected boolean shouldAddToolbar() {
        return false;
    }

    @Override
    public void drawFG(GuiGraphics g, int offsetX, int offsetY, int mouseX, int mouseY) {
        super.drawFG(g, offsetX, offsetY, mouseX, mouseY);
        String state = !menu.attached ? "detached" : !menu.online ? "offline" : "ready";
        g.drawString(font, Component.translatable("gui.lumina_multiblock.pattern_assembly." + state), 8, 17, state.equals("ready") ? TEXT : WARN, false);
        g.drawString(font, Component.translatable("gui.lumina_multiblock.pattern_assembly.materials"), LIST_X, 6, TEXT, false);
        g.drawString(font, Component.translatable("gui.lumina_multiblock.pattern_assembly.returning"), LIST_X, 97, TEXT, false);
        SHEET.copy().src(20, menu.contents.materials().isEmpty() ? 224 : overButton(mouseX, mouseY) ? 212 : 200, BUTTON, BUTTON)
                .dest(BUTTON_X, BUTTON_Y).blit(g);
        drawList(g, 0);
        drawList(g, 1);
        List<Slot> slots = menu.getSlots(SlotSemantics.ENCODED_PATTERN);
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);      // over the item
        for (int i = 0; i < slots.size(); i++)
            if (slots.get(i).hasItem() && (menu.unknown >> i & 1) != 0)
                TRIANGLE.copy().dest(slots.get(i).x + 3, slots.get(i).y + 9).blit(g);
        g.pose().popPose();
    }

    @Override
    protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        List<Component> lines = super.getTooltipFromContainerItem(stack);
        int at = hoveredSlot == null ? -1 : menu.getSlots(SlotSemantics.ENCODED_PATTERN).indexOf(hoveredSlot);
        if (at >= 0 && (menu.unknown >> at & 1) != 0) {
            lines = new ArrayList<>(lines);
            lines.add(Component.translatable("gui.lumina_multiblock.pattern_assembly.unknown"));
        }
        return lines;
    }

    // ── what it holds ──

    private List<GenericStack> list(int which) {
        return which == 0 ? menu.contents.materials() : menu.contents.returning();
    }

    private int maxScroll(int which) {
        return Math.max(0, (list(which).size() + COLUMNS - 1) / COLUMNS - ROWS);
    }

    private void drawList(GuiGraphics g, int which) {
        List<GenericStack> stacks = list(which);
        int y = LIST_Y[which], range = maxScroll(which);
        scroll[which] = Math.min(scroll[which], range);
        for (int i = 0; i < COLUMNS * ROWS && scroll[which] * COLUMNS + i < stacks.size(); i++) {
            GenericStack stack = stacks.get(scroll[which] * COLUMNS + i);
            int sx = LIST_X + i % COLUMNS * 18, sy = y + i / COLUMNS * 18;
            AEKeyRendering.drawInGui(minecraft, g, sx, sy, stack.what());
            StackSizeRenderer.renderSizeLabel(g, font, sx, sy, stack.what().formatAmount(stack.amount(), AmountFormat.SLOT));
        }
        int handle = range == 0 ? BAR_H : Math.max(8, BAR_H * ROWS / (range + ROWS));
        int top = y + (range == 0 ? 0 : (BAR_H - handle) * scroll[which] / range);
        g.fill(BAR_X, top, BAR_X + 4, top + handle, HANDLE);
    }

    private boolean overButton(double mouseX, double mouseY) {
        return mouseX >= leftPos + BUTTON_X && mouseX < leftPos + BUTTON_X + BUTTON && mouseY >= topPos + BUTTON_Y && mouseY < topPos + BUTTON_Y + BUTTON;
    }

    /** The list at that place, or -1. */
    private int listAt(double mouseX, double mouseY) {
        double mx = mouseX - leftPos, my = mouseY - topPos;
        for (int which = 0; which < 2; which++)
            if (mx >= LIST_X && mx < BAR_X + 5 && my >= LIST_Y[which] && my < LIST_Y[which] + BAR_H)
                return which;
        return -1;
    }

    @Override
    protected void renderTooltip(GuiGraphics g, int x, int y) {
        if (overButton(x, y)) {
            drawTooltip(g, x, y, List.of(Component.translatable("gui.lumina_multiblock.pattern_assembly.return"),
                    Component.translatable("gui.lumina_multiblock.pattern_assembly.return.hint")));
            return;
        }
        int which = listAt(x, y), column = (x - leftPos - LIST_X) / 18;
        if (which >= 0 && column < COLUMNS) {
            int index = (scroll[which] + (y - topPos - LIST_Y[which]) / 18) * COLUMNS + column;
            if (index < list(which).size()) {
                GenericStack stack = list(which).get(index);
                List<Component> lines = new ArrayList<>(AEKeyRendering.getTooltip(stack.what()));
                lines.add(1, Component.literal(stack.what().formatAmount(stack.amount(), AmountFormat.FULL)));
                drawTooltip(g, x, y, lines);
                return;
            }
        }
        super.renderTooltip(g, x, y);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && overButton(mouseX, mouseY)) {
            if (!menu.contents.materials().isEmpty()) {
                menu.returnMaterials();
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
        int which = listAt(mouseX, mouseY);
        if (which >= 0) {
            scroll[which] = Mth.clamp(scroll[which] - (int) Math.signum(deltaY), 0, maxScroll(which));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, deltaX, deltaY);
    }
}
