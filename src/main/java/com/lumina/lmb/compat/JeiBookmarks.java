package com.lumina.lmb.compat;

import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.runtime.IBookmarkManager;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.function.Predicate;

/**
 * JEI side of {@link Bookmarks}. Older JEI 15 builds (the ones GregTech Leisure ships) have no public bookmark
 * manager: for them this goes to the list behind the bookmark overlay. Only loaded with JEI.
 */
final class JeiBookmarks {
    private JeiBookmarks() {
    }

    /** False when JEI has not started yet; the ones that were new go into {@code added}. */
    static boolean add(Collection<Item> items, Collection<Item> added) {
        IJeiRuntime runtime = StructuresJei.runtime;
        if (runtime == null)
            return false;
        Predicate<ITypedIngredient<?>> adder = hasBookmarkManager() ? toManager(runtime) : toList(runtime);
        for (Item item : items)
            runtime.getIngredientManager().createTypedIngredient(VanillaTypes.ITEM_STACK, new ItemStack(item)).ifPresent(typed -> {
                if (adder.test(typed))
                    added.add(item);
            });
        return true;
    }

    private static boolean hasBookmarkManager() {
        try {
            IJeiRuntime.class.getMethod("getBookmarkManager");
            return true;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    private static Predicate<ITypedIngredient<?>> toManager(IJeiRuntime runtime) {
        IBookmarkManager manager = runtime.getBookmarkManager();
        return typed -> !manager.contains(typed) && manager.add(typed);
    }

    // Old JEI: BookmarkOverlay.bookmarkList is JEI's own list; its add() saves the bookmark file and refreshes the overlay.
    private static Predicate<ITypedIngredient<?>> toList(IJeiRuntime runtime) {
        try {
            Object overlay = runtime.getBookmarkOverlay();
            Field listField = overlay.getClass().getDeclaredField("bookmarkList");
            listField.setAccessible(true);
            Object list = listField.get(overlay);
            Class<?> bookmarkType = Class.forName("mezz.jei.gui.bookmarks.IBookmark");
            Method create = Class.forName("mezz.jei.gui.bookmarks.IngredientBookmark")
                    .getMethod("create", ITypedIngredient.class, IIngredientManager.class);
            Method contains = list.getClass().getMethod("contains", bookmarkType);
            Method add = list.getClass().getMethod("add", bookmarkType);
            return typed -> {
                try {
                    Object bookmark = create.invoke(null, typed, runtime.getIngredientManager());
                    return !(Boolean) contains.invoke(list, bookmark) && (Boolean) add.invoke(list, bookmark);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException("cannot add to the old JEI bookmark list", e);
                }
            };
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("old JEI bookmark list not found", e);
        }
    }
}
