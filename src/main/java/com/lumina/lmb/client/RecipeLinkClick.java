package com.lumina.lmb.client;

import com.lumina.lmb.builder.RecipeLink;
import com.lumina.lmb.compat.Bookmarks;
import com.lumina.lmb.compat.StructuresEmi;
import com.lumina.lmb.compat.StructuresJei;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.fml.ModList;
import org.lwjgl.glfw.GLFW;

import java.util.List;

/** A click on a {@link RecipeLink} in chat: an item's recipes, in EMI when it is there, else in JEI; or all of them bookmarked in both. */
public final class RecipeLinkClick {
    private RecipeLinkClick() {
    }

    public static void onMousePressed(ScreenEvent.MouseButtonPressed.Pre event) {
        if (event.getButton() != GLFW.GLFW_MOUSE_BUTTON_LEFT || !(event.getScreen() instanceof ChatScreen))
            return;
        Style style = Minecraft.getInstance().gui.getChat().getClickedComponentStyleAt(event.getMouseX(), event.getMouseY());
        List<Item> all = RecipeLink.bookmarksOf(style);
        if (!all.isEmpty()) {
            event.setCanceled(true);
            // in chat, as the chat screen is open over the action bar
            Minecraft.getInstance().gui.getChat().addMessage(Bookmarks.add(all));
            return;
        }
        Item item = RecipeLink.itemOf(style);
        if (item == null)
            return;
        event.setCanceled(true);
        // with both installed EMI is the one the player sees
        if (ModList.get().isLoaded("emi"))
            StructuresEmi.showRecipes(new ItemStack(item));
        else if (ModList.get().isLoaded("jei"))
            StructuresJei.showRecipes(new ItemStack(item));
    }
}
