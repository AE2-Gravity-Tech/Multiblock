package com.lumina.lmb.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

import com.lumina.lmb.LuminaMultiBlock;
import com.lumina.lmb.assembly.StockAssemblyBlockEntity;
import com.lumina.lmb.assembly.StockAssemblyBlockEntity.AutoPull;
import com.lumina.lmb.assembly.StockAssemblyMenu;
import com.lumina.lmb.compat.CircuitNumber;

import appeng.api.client.AEKeyRendering;
import appeng.api.stacks.AmountFormat;
import appeng.api.stacks.GenericStack;
import appeng.client.gui.AEBaseScreen;
import appeng.client.gui.Icon;
import appeng.client.gui.me.common.StackSizeRenderer;
import appeng.client.gui.style.Blitter;
import appeng.client.gui.style.ScreenStyle;
import appeng.client.gui.widgets.IconButton;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The stock assembly's GUI. Background: assets/lumina_multiblock/textures/gui/stock_assembly.png
 * (made by tools/large_factory_gui_texture.py); positions: assets/ae2/screens/lmb_stock_assembly.json. Pages of marked
 * materials, each with the network's stock of it below, as on GregTech's ME stocking input; marks the network makes are dark and
 * cannot be changed. At the bottom right the circuit, as what it makes: a click goes to the next one the marks can use. A mark no recipe wants wears a triangle, and its tooltip says so.
 */
public class StockAssemblyScreen extends AEBaseScreen<StockAssemblyMenu> {
    private static final int TEXT = 0xFF413F54, WARN = 0xFF8A3E00;
    /** the first mark, and from a row of marks to the next; the stock of a mark is right below it */
    private static final int MARK_X = 8, MARK_Y = 28, SLOT = 18, ROW_STEP = 39;
    private static final int PAGE = StockAssemblyMenu.COLUMNS * StockAssemblyMenu.PAGE_ROWS, PAGES = StockAssemblyBlockEntity.MARKS / PAGE;
    private static final int PAGE_X = 162, PAGE_Y = 47;
    private static final int CIRCUIT_X = 155, CIRCUIT_Y = 83;
    /** lines of the circuit's tooltip */
    private static final int CHOICES_SHOWN = 12;
    private static final Blitter SHEET = Blitter.texture(
            ResourceLocation.fromNamespaceAndPath(LuminaMultiBlock.MODID, "textures/gui/stock_assembly.png"), 512, 256);
    private static final Blitter TRIANGLE = SHEET.copy().src(0, 200, 13, 7), DARK_SLOT = SHEET.copy().src(20, 200, 16, 16);

    private final IconButton pageUp, pageDown;
    private int page;

    public StockAssemblyScreen(StockAssemblyMenu menu, Inventory playerInventory, Component title, ScreenStyle style) {
        super(menu, playerInventory, title, style);
        addToLeftToolbar(new StateButton(() -> menu.setWorking(!menu.working), () -> menu.working ? Icon.ARROW_RIGHT : Icon.CLEAR,
                () -> hint(menu.working ? "working" : "stopped")));
        addToLeftToolbar(new StateButton(() -> menu.setAutoPull(next(menu.autoPull)), () -> pulls() ? Icon.TYPE_FILTER_ALL : Icon.AUTO_EXPORT_OFF,
                () -> hint("auto_" + menu.autoPull.name().toLowerCase(Locale.ROOT))) {
            // AE2 has icons for these two, but no picture for them
            @Override
            protected Item getItemOverlay() {
                return switch (menu.autoPull) {
                    case ITEMS -> Items.IRON_INGOT;
                    case FLUIDS -> Items.WATER_BUCKET;
                    default -> null;
                };
            }
        });
        pageUp = new StateButton(() -> turnTo(page - 1), () -> Icon.ARROW_UP, () -> List.of(text("page_up")));
        pageDown = new StateButton(() -> turnTo(page + 1), () -> Icon.ARROW_DOWN, () -> List.of(text("page_down")));
        widgets.add("pageUp", pageUp);
        widgets.add("pageDown", pageDown);
    }

    private static AutoPull next(AutoPull mode) {
        return AutoPull.values()[(mode.ordinal() + 1) % AutoPull.values().length];
    }

    private static MutableComponent text(String key, Object... args) {
        return Component.translatable("gui.lumina_multiblock.stock_assembly." + key, args);
    }

    /** What is set, and below it what that does. */
    private static List<Component> hint(String key) {
        return List.of(text(key), text(key + ".hint").withStyle(ChatFormatting.GRAY));
    }

    private void turnTo(int to) {
        page = Mth.clamp(to, 0, PAGES - 1);
    }

    @Override
    protected void updateBeforeRender() {
        super.updateBeforeRender();
        for (int row = 0; row < StockAssemblyMenu.MARK_ROWS.length; row++)
            setSlotsHidden(StockAssemblyMenu.MARK_ROWS[row], pulls() || row / StockAssemblyMenu.PAGE_ROWS != page);
        pageUp.active = page > 0;
        pageDown.active = page < PAGES - 1;
    }

    /** The network makes the marks. */
    private boolean pulls() {
        return menu.autoPull != AutoPull.OFF;
    }

    @Override
    public void drawFG(GuiGraphics g, int offsetX, int offsetY, int mouseX, int mouseY) {
        super.drawFG(g, offsetX, offsetY, mouseX, mouseY);
        String state = !menu.attached ? "pattern_assembly.detached" : !menu.online ? "pattern_assembly.offline"
                : !menu.working ? "stock_assembly.stopped" : pulls() ? "stock_assembly.pulling"
                : marks().stream().noneMatch(Slot::hasItem) ? "stock_assembly.empty" : needsCircuit() ? "stock_assembly.needs_circuit"
                : "stock_assembly.ready";
        boolean warn = state.startsWith("pattern") || !menu.working || state.endsWith("circuit");
        g.drawString(font, Component.translatable("gui.lumina_multiblock." + state), 8, 17, warn ? WARN : TEXT, false);
        String shownPage = page + 1 + "/" + PAGES;
        g.drawString(font, shownPage, PAGE_X - font.width(shownPage) / 2, PAGE_Y, TEXT, false);
        drawStocks(g);
        drawCircuit(g);
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);      // over the item
        List<Slot> marks = marks();
        for (int i = page * PAGE; i < (page + 1) * PAGE; i++)
            if (!pulls() && unused(i))
                triangle(g, marks.get(i));
        g.pose().popPose();
    }

    /** What the chosen circuit makes, with its number; only the number when the marks make nothing with it. */
    private void drawCircuit(GuiGraphics g) {
        for (GenericStack choice : menu.choices.slots())
            if (menu.circuit > 0 && choice.amount() == menu.circuit) {
                AEKeyRendering.drawInGui(minecraft, g, CIRCUIT_X, CIRCUIT_Y, choice.what());
                StackSizeRenderer.renderSizeLabel(g, font, CIRCUIT_X, CIRCUIT_Y, Integer.toString(menu.circuit));
                return;
            }
        CircuitNumber.draw(g, CIRCUIT_X, CIRCUIT_Y, menu.circuit);
    }

    private boolean needsCircuit() {
        return !menu.choices.slots().isEmpty() && menu.choices.slots().stream().noneMatch(c -> c.amount() == menu.circuit);
    }

    private boolean overCircuit(double x, double y) {
        double mx = x - leftPos, my = y - topPos;
        return mx >= CIRCUIT_X && mx < CIRCUIT_X + 16 && my >= CIRCUIT_Y && my < CIRCUIT_Y + 16;
    }

    /** To the next circuit up or down that the marks can use, with none (0) between the last and the first; with nothing marked, by one. */
    private void turnCircuit(boolean up) {
        int now = menu.circuit, to = 0;
        if (menu.choices.slots().isEmpty()) {
            to = Mth.clamp(now + (up ? 1 : -1), 0, StockAssemblyBlockEntity.MAX_CIRCUIT);
        } else {
            // in ascending order
            for (GenericStack choice : menu.choices.slots()) {
                int number = (int) choice.amount();
                if (up && number > now) {
                    to = number;
                    break;
                }
                if (!up && (now == 0 || number < now))
                    to = number;
            }
        }
        menu.setCircuit(to);
    }

    private List<Component> circuitTooltip() {
        List<Component> lines = new ArrayList<>();
        lines.add(menu.circuit == 0 ? text("circuit.none") : text("circuit", menu.circuit));
        List<GenericStack> choices = menu.choices.slots();
        int at = 0;
        while (at < choices.size() - 1 && choices.get(at).amount() < menu.circuit)
            at++;
        int first = Mth.clamp(at - CHOICES_SHOWN / 2, 0, Math.max(0, choices.size() - CHOICES_SHOWN));
        for (int i = first; i < Math.min(choices.size(), first + CHOICES_SHOWN); i++) {
            GenericStack choice = choices.get(i);
            boolean chosen = choice.amount() == menu.circuit;
            lines.add(Component.literal((chosen ? "> " : "  ") + choice.amount() + "  ").append(choice.what().getDisplayName())
                    .withStyle(chosen ? ChatFormatting.WHITE : ChatFormatting.GRAY));
        }
        if (choices.size() > CHOICES_SHOWN)
            lines.add(text("circuit.of", CHOICES_SHOWN, choices.size()).withStyle(ChatFormatting.GRAY));
        lines.add(text("circuit.hint").withStyle(ChatFormatting.DARK_GRAY));
        return lines;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (overCircuit(mouseX, mouseY) && button <= 1) {
            turnCircuit(button == 0);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private static int markX(int onPage) {
        return MARK_X + onPage % StockAssemblyMenu.COLUMNS * SLOT;
    }

    private static int markY(int onPage) {
        return MARK_Y + onPage / StockAssemblyMenu.COLUMNS * ROW_STEP;
    }

    /** Below each mark how much of it the network has; the marks themselves are slots, unless the network makes them. */
    private void drawStocks(GuiGraphics g) {
        for (int i = 0; i < PAGE; i++) {
            GenericStack stock = menu.stocks.slot(page * PAGE + i);
            int x = markX(i), y = markY(i);
            if (pulls()) {
                DARK_SLOT.copy().dest(x, y).blit(g);
                if (stock != null)
                    AEKeyRendering.drawInGui(minecraft, g, x, y, stock.what());
            }
            if (stock != null && stock.amount() > 0) {
                AEKeyRendering.drawInGui(minecraft, g, x, y + SLOT, stock.what());
                StackSizeRenderer.renderSizeLabel(g, font, x, y + SLOT, stock.what().formatAmount(stock.amount(), AmountFormat.SLOT));
            }
        }
    }

    /** The mark on this page whose slot, or stock below it, is there; -1 for none. */
    private int markAt(int mx, int my) {
        for (int i = 0; i < PAGE; i++)
            if (mx >= markX(i) && mx < markX(i) + 16 && my >= markY(i) && my < markY(i) + SLOT + 16)
                return i;
        return -1;
    }

    private static void triangle(GuiGraphics g, Slot slot) {
        if (slot.hasItem())
            TRIANGLE.copy().dest(slot.x + 3, slot.y + 9).blit(g);
    }

    private List<Slot> marks() {
        List<Slot> all = new ArrayList<>();
        for (var row : StockAssemblyMenu.MARK_ROWS)
            all.addAll(menu.getSlots(row));
        return all;
    }

    private boolean unused(int mark) {
        return mark >= 0 && (menu.unused >> mark & 1) != 0;
    }

    @Override
    protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        List<Component> lines = super.getTooltipFromContainerItem(stack);
        if (hoveredSlot != null && unused(marks().indexOf(hoveredSlot))) {
            lines = new ArrayList<>(lines);
            lines.add(text("unused"));
        }
        return lines;
    }

    @Override
    protected void renderTooltip(GuiGraphics g, int x, int y) {
        if (overCircuit(x, y)) {
            drawTooltip(g, x, y, circuitTooltip());
            return;
        }
        int my = y - topPos;
        int mark = markAt(x - leftPos, my);
        if (mark >= 0 && (pulls() || my >= markY(mark) + SLOT)) {
            GenericStack stock = menu.stocks.slot(page * PAGE + mark);
            if (stock != null) {
                List<Component> lines = new ArrayList<>(AEKeyRendering.getTooltip(stock.what()));
                lines.add(1, text("stock", stock.what().formatAmount(stock.amount(), AmountFormat.FULL)));
                drawTooltip(g, x, y, lines);
                return;
            }
        } else if (mark >= 0 && hoveredSlot != null && !hoveredSlot.hasItem() && menu.getCarried().isEmpty()) {
            drawTooltip(g, x, y, hint("mark"));
            return;
        }
        super.renderTooltip(g, x, y);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double deltaX, double deltaY) {
        if (overCircuit(mouseX, mouseY)) {
            turnCircuit(deltaY > 0);
            return true;
        }
        if (markAt((int) mouseX - leftPos, (int) mouseY - topPos) >= 0) {
            turnTo(page - (int) Math.signum(deltaY));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, deltaX, deltaY);
    }

    /** A button of AE2's that shows a state. */
    private static class StateButton extends IconButton {
        private final Supplier<Icon> icon;
        private final Supplier<List<Component>> tooltip;

        StateButton(Runnable press, Supplier<Icon> icon, Supplier<List<Component>> tooltip) {
            super(button -> press.run());
            this.icon = icon;
            this.tooltip = tooltip;
        }

        @Override
        protected Icon getIcon() {
            return icon.get();
        }

        @Override
        public List<Component> getTooltipMessage() {
            return tooltip.get();
        }
    }
}
