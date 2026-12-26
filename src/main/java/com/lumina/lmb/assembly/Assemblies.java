package com.lumina.lmb.assembly;

import java.math.BigInteger;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BiFunction;

import org.jetbrains.annotations.Nullable;

import appeng.api.stacks.AEKey;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The machines the pattern assembly and the stock assembly work for. To let a structure use them: allow
 * {@link AssemblyContent#PATTERN} and {@link AssemblyContent#STOCK} in one of its roles, register here what it can make, and let its
 * controller work on the {@link AssemblyBlockEntity#orders()} of the assemblies it finds in itself.
 */
public final class Assemblies {
    private static final Map<String, AssemblyRecipes> MACHINES = new LinkedHashMap<>();
    private static @Nullable BiFunction<MinecraftServer, Map<AEKey, BigInteger>, ItemStack> recovery;

    private Assemblies() {
    }

    /** During mod construction or common setup. {@code definition}: the id of the structure. */
    public static synchronized void register(String definition, AssemblyRecipes recipes) {
        MACHINES.put(definition, recipes);
    }

    /** One item that holds everything a broken assembly had in it; without this the contents drop as AE2 drops them. */
    public static void recoverInto(BiFunction<MinecraftServer, Map<AEKey, BigInteger>, ItemStack> item) {
        recovery = item;
    }

    static @Nullable BiFunction<MinecraftServer, Map<AEKey, BigInteger>, ItemStack> recovery() {
        return recovery;
    }

    static @Nullable AssemblyRecipes of(String definition) {
        return MACHINES.get(definition);
    }

    static Collection<AssemblyRecipes> all() {
        return MACHINES.values();
    }

    static @Nullable AssemblyRecipe find(Level level, ResourceLocation id) {
        for (AssemblyRecipes machine : MACHINES.values()) {
            AssemblyRecipe found = machine.find(level, id);
            if (found != null)
                return found;
        }
        return null;
    }
}
