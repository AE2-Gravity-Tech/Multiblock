package com.lumina.lmb.compat;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.runtime.EmiFavorites;
import dev.emi.emi.runtime.EmiReloadManager;
import net.minecraft.world.item.Item;

import java.util.Collection;

/** EMI side of {@link Bookmarks}. EMI has no public API for adding a favourite, so this calls its runtime class. Only loaded with EMI. */
final class EmiBookmarks {
    private EmiBookmarks() {
    }

    /** False when EMI has not loaded yet; the ones that were new go into {@code added}. */
    static boolean add(Collection<Item> items, Collection<Item> added) {
        if (!EmiReloadManager.isLoaded())
            return false;
        for (Item item : items) {
            EmiStack stack = EmiStack.of(item);
            if (EmiFavorites.favorites.stream().noneMatch(f -> EmiIngredient.areEqual(f.getStack(), stack))) {
                EmiFavorites.addFavorite(stack);
                added.add(item);
            }
        }
        return true;
    }
}
