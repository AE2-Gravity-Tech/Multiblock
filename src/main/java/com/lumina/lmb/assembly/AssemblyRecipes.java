package com.lumina.lmb.assembly;

import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.storage.MEStorage;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

/** What a machine can make for the assemblies built into it; see {@link Assemblies#register}. */
public interface AssemblyRecipes {
    @Nullable
    AssemblyRecipe find(Level level, ResourceLocation id);

    /**
     * What a pattern that makes {@code outputs} out of exactly {@code pushed} asks for, or null if it is no recipe of this machine.
     * Things that are not used up may be left out of the pattern when {@code network} has them; with no network they count as there.
     */
    @Nullable
    Match match(Level level, List<GenericStack> outputs, Map<AEKey, Long> pushed, @Nullable MEStorage network, @Nullable IActionSource by);

    List<? extends AssemblyRecipe> all(Level level);

    /** The recipes that amounts like these cover alone; the ones with more materials first. */
    List<? extends AssemblyRecipe> covered(Level level, Map<AEKey, Long> have);

    /** @param runs in one copy of the pattern
     *  @param used what they use up; the rest of what was pushed goes back */
    record Match(AssemblyRecipe recipe, long runs, Map<AEKey, Long> used) {
    }
}
