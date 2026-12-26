package com.lumina.lmb.assembly;

import com.lumina.lmb.assembly.StockAssemblyBlockEntity.AutoPull;

import appeng.menu.AEBaseMenu;
import appeng.menu.SlotSemantic;
import appeng.menu.SlotSemantics;
import appeng.menu.guisync.GuiSync;
import appeng.menu.slot.FakeSlot;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;

/** The stock assembly: the marked materials with the network's stock of them. */
public class StockAssemblyMenu extends AEBaseMenu {
    /** Marks in a row, and rows on a page of the screen. */
    public static final int COLUMNS = 8, PAGE_ROWS = 2;
    public static final SlotSemantic[] MARK_ROWS = new SlotSemantic[StockAssemblyBlockEntity.MARKS / COLUMNS];
    private static final String SET_AUTO_PULL = "setAutoPull", SET_WORKING = "setWorking", SET_CIRCUIT = "setCircuit";
    private static final int STOCKS_EVERY_TICKS = 4;

    static {
        for (int i = 0; i < MARK_ROWS.length; i++)
            MARK_ROWS[i] = SlotSemantics.register("STOCK_ASSEMBLY_MARK_ROW_" + i, false);
    }

    private final StockAssemblyBlockEntity assembly;
    private int ticks;

    @GuiSync(10)
    public boolean attached;
    /** on a running ME network */
    @GuiSync(11)
    public boolean online;
    /** a bit for each mark no recipe wants */
    @GuiSync(12)
    public long unused;
    @GuiSync(15)
    public StockView stocks = StockView.EMPTY;
    @GuiSync(16)
    public AutoPull autoPull = AutoPull.OFF;
    @GuiSync(17)
    public boolean working = true;
    @GuiSync(18)
    public int circuit;
    /** what the marks can make by circuit; the amounts are the circuits' numbers */
    @GuiSync(19)
    public StockView choices = StockView.EMPTY;

    public StockAssemblyMenu(MenuType<?> menuType, int id, Inventory playerInventory, StockAssemblyBlockEntity assembly) {
        super(menuType, id, playerInventory, assembly);
        this.assembly = assembly;
        var marks = assembly.getMarks().createMenuWrapper();
        for (int i = 0; i < marks.size(); i++) {
            var slot = new FakeSlot(marks, i);
            slot.setHideAmount(true);
            addSlot(slot, MARK_ROWS[i / COLUMNS]);
        }
        createPlayerInventorySlots(playerInventory);
        registerClientAction(SET_AUTO_PULL, AutoPull.class, this::setAutoPull);
        registerClientAction(SET_WORKING, Boolean.class, this::setWorking);
        registerClientAction(SET_CIRCUIT, Integer.class, this::setCircuit);
    }

    public void setAutoPull(AutoPull mode) {
        if (isClientSide())
            sendClientAction(SET_AUTO_PULL, mode);
        else if (mode != null)
            assembly.setAutoPull(mode);
    }

    public void setWorking(Boolean on) {
        if (isClientSide())
            sendClientAction(SET_WORKING, on);
        else if (on != null)
            assembly.setWorking(on);
    }

    public void setCircuit(Integer number) {
        if (isClientSide())
            sendClientAction(SET_CIRCUIT, number);
        else if (number != null)
            assembly.setCircuit(number);
    }

    @Override
    public void broadcastChanges() {
        if (isServerSide()) {
            attached = assembly.isAttached();
            online = assembly.getMainNode().isActive();
            unused = assembly.unusedMarks();
            autoPull = assembly.autoPull();
            working = assembly.isWorking();
            circuit = assembly.circuit();
            if (ticks++ % STOCKS_EVERY_TICKS == 0) {
                stocks = new StockView(assembly.stocks());
                choices = new StockView(assembly.choices());
            }
        }
        super.broadcastChanges();
    }
}
