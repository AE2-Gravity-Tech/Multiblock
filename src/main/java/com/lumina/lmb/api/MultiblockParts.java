package com.lumina.lmb.api;

import net.minecraft.world.level.ItemLike;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Where mods register the controllers and ports of their machines, so players find them all in the lib's creative tab. The
 * blocks keep their own mod's ids; the structure itself is registered with {@link Multiblocks}. Wrap the item's registration:
 * <pre>ITEM = MultiblockParts.controller(ITEMS.registerSimpleBlockItem("my_machine", BLOCK));</pre>
 */
public final class MultiblockParts {
    private static final List<Supplier<? extends ItemLike>> CONTROLLERS = new ArrayList<>(), PORTS = new ArrayList<>();

    private MultiblockParts() {}

    /** The block a machine is run from. */
    public static <T extends Supplier<? extends ItemLike>> T controller(T item) {
        return add(CONTROLLERS, item);
    }

    /** A block that joins a machine to something outside: energy, a network, … */
    public static <T extends Supplier<? extends ItemLike>> T port(T item) {
        return add(PORTS, item);
    }

    // mods are constructed in parallel
    private static synchronized <T extends Supplier<? extends ItemLike>> T add(List<Supplier<? extends ItemLike>> to, T item) {
        to.add(item);
        return item;
    }

    public static synchronized void forEachController(Consumer<ItemLike> action) {
        CONTROLLERS.forEach(item -> action.accept(item.get()));
    }

    public static synchronized void forEachPort(Consumer<ItemLike> action) {
        PORTS.forEach(item -> action.accept(item.get()));
    }
}
