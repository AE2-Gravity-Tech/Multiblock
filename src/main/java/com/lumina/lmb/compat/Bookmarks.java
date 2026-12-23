package com.lumina.lmb.compat;

import com.lumina.lmb.LuminaMultiBlock;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraftforge.fml.ModList;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * Puts items into the player's JEI bookmarks and EMI favourites, whichever are there. A version of either
 * that does it differently only fails on its own side.
 */
public final class Bookmarks {
    private Bookmarks() {
    }

    /** Adds them and says how it went. */
    public static Component add(Collection<Item> items) {
        Set<Item> added = new HashSet<>();
        boolean ready = false;
        if (ModList.get().isLoaded("jei")) {
            try {
                ready |= JeiBookmarks.add(items, added);
            } catch (LinkageError | RuntimeException e) {
                LuminaMultiBlock.LOGGER.warn("cannot add JEI bookmarks", e);
            }
        }
        if (ModList.get().isLoaded("emi")) {
            try {
                ready |= EmiBookmarks.add(items, added);
            } catch (LinkageError | RuntimeException e) {
                LuminaMultiBlock.LOGGER.warn("cannot add EMI favourites", e);
            }
        }
        if (!ready)
            return Component.translatable("lumina_multiblock.builder.bookmark_unavailable");
        return added.isEmpty() ? Component.translatable("lumina_multiblock.builder.bookmark_none")
                : Component.translatable("lumina_multiblock.builder.bookmarked", added.size(), items.size());
    }
}
