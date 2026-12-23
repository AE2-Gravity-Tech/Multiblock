package com.lumina.lmb.compat;

import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.runtime.IBookmarkManager;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.Collection;

/** JEI side of {@link Bookmarks}. Only loaded with JEI. */
final class JeiBookmarks {
    private JeiBookmarks() {
    }

    /** False when JEI has not started yet; the ones that were new go into {@code added}. */
    static boolean add(Collection<Item> items, Collection<Item> added) {
        IJeiRuntime runtime = StructuresJei.runtime;
        if (runtime == null)
            return false;
        IBookmarkManager manager = runtime.getBookmarkManager();
        for (Item item : items)
            runtime.getIngredientManager().createTypedIngredient(VanillaTypes.ITEM_STACK, new ItemStack(item), true).ifPresent(typed -> {
                if (!manager.contains(typed) && manager.add(typed))
                    added.add(item);
            });
        return true;
    }
}
