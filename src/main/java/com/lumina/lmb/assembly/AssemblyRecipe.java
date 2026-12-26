package com.lumina.lmb.assembly;

import java.util.List;
import java.util.Map;
import java.util.Set;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;

import net.minecraft.resources.ResourceLocation;

/** A recipe of a machine that assemblies are built into, as far as the assemblies need to know it. */
public interface AssemblyRecipe {
    /** Different from those of all other machines' recipes too: orders are saved with it. */
    ResourceLocation id();

    /** Everything one run makes. */
    List<GenericStack> outputs();

    /** Other amounts of a run (energy and the like) whose totals the machine has to be able to count. */
    default long[] perRun() {
        return new long[0];
    }

    /**
     * As GregTech's programmed circuit: a number that tells apart recipes of the same materials, or with some of another's, chosen in
     * the stock assembly; 0 if it needs none. A pattern says what it makes, so orders do not ask for it.
     */
    default int circuit() {
        return 0;
    }

    /** The runs, up to {@code limit}, that these amounts cover alone. */
    long most(Map<AEKey, Long> have, long limit);

    /** Of these amounts, what so many runs (no more than {@link #most} says) use up. */
    Map<AEKey, Long> usedUp(Map<AEKey, Long> have, long runs);

    /** Whether any amount of this could go into it. */
    boolean takes(AEKey key);

    /** What a run needs of these: the things it uses up, and those that only have to be there. */
    default Set<AEKey> uses(Map<AEKey, Long> have) {
        return usedUp(have, 1).keySet();
    }
}
