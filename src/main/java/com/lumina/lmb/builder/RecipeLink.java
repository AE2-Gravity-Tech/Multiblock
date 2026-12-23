package com.lumina.lmb.builder;

import com.lumina.lmb.LuminaMultiBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Links in chat for what a build is short of: an item's name that opens its recipes, and one that bookmarks
 * them all. No such commands exist: the client takes the click before it is sent ({@code client.RecipeLinkClick}).
 */
public final class RecipeLink {
    private static final String COMMAND = "/" + LuminaMultiBlock.MODID + " recipes ";
    private static final String BOOKMARK = "/" + LuminaMultiBlock.MODID + " bookmark ";

    private RecipeLink() {
    }

    public static Component of(Item item) {
        return item.getDescription().copy().withStyle(style -> style
                .withColor(ChatFormatting.AQUA)
                .withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, COMMAND + BuiltInRegistries.ITEM.getKey(item)))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_ITEM, new HoverEvent.ItemStackInfo(new ItemStack(item)))));
    }

    /** One link for all of them; the items travel in it, so an older message still bookmarks its own. */
    public static Component bookmarkAll(Collection<Item> items) {
        String ids = items.stream().map(item -> BuiltInRegistries.ITEM.getKey(item).toString()).collect(Collectors.joining(" "));
        return Component.translatable("lumina_multiblock.builder.bookmark_all").withStyle(style -> style
                .withColor(ChatFormatting.GOLD)
                .withUnderlined(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, BOOKMARK + ids)));
    }

    /** The item a clicked text links to, or null when it is no such link. */
    public static @Nullable Item itemOf(@Nullable Style style) {
        List<Item> items = items(style, COMMAND);
        return items.isEmpty() ? null : items.get(0);
    }

    /** What a clicked {@link #bookmarkAll} holds; empty when it is no such link. */
    public static List<Item> bookmarksOf(@Nullable Style style) {
        return items(style, BOOKMARK);
    }

    private static List<Item> items(@Nullable Style style, String command) {
        ClickEvent click = style == null ? null : style.getClickEvent();
        if (click == null || click.getAction() != ClickEvent.Action.RUN_COMMAND || !click.getValue().startsWith(command))
            return List.of();
        List<Item> items = new ArrayList<>();
        for (String name : click.getValue().substring(command.length()).split(" ")) {
            ResourceLocation id = ResourceLocation.tryParse(name);
            if (id != null)
                BuiltInRegistries.ITEM.getOptional(id).ifPresent(items::add);
        }
        return items;
    }
}
