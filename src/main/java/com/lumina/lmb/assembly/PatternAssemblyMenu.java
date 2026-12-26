package com.lumina.lmb.assembly;

import appeng.menu.AEBaseMenu;
import appeng.menu.SlotSemantics;
import appeng.menu.guisync.GuiSync;
import appeng.menu.slot.RestrictedInputSlot;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;

/** The pattern assembly: its patterns, which of them the machine cannot make, and what it holds for its orders. */
public class PatternAssemblyMenu extends AEBaseMenu {
    private static final String RETURN = "returnMaterials";

    private final PatternAssemblyBlockEntity assembly;

    @GuiSync(10)
    public boolean attached;
    /** on a running ME network */
    @GuiSync(11)
    public boolean online;
    /** a bit for each slot */
    @GuiSync(12)
    public long unknown;
    @GuiSync(13)
    public AssemblyContents contents = AssemblyContents.EMPTY;

    public PatternAssemblyMenu(MenuType<?> menuType, int id, Inventory playerInventory, PatternAssemblyBlockEntity assembly) {
        super(menuType, id, playerInventory, assembly);
        this.assembly = assembly;
        for (int i = 0; i < PatternAssemblyBlockEntity.SLOTS; i++) {
            RestrictedInputSlot slot = new RestrictedInputSlot(RestrictedInputSlot.PlacableItemType.ENCODED_PATTERN, assembly.getPatterns(), i);
            slot.setStackLimit(1);
            addSlot(slot, SlotSemantics.ENCODED_PATTERN);
        }
        createPlayerInventorySlots(playerInventory);
        registerClientAction(RETURN, assembly::returnMaterials);
    }

    /** Called on the client. */
    public void returnMaterials() {
        sendClientAction(RETURN);
    }

    @Override
    public void broadcastChanges() {
        if (isServerSide()) {
            attached = assembly.isAttached();
            online = assembly.getMainNode().isActive();
            unknown = assembly.unknownPatterns();
            contents = assembly.contents();
        }
        super.broadcastChanges();
    }
}
