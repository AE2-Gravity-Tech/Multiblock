package com.lumina.lmb.core;

import java.util.List;

/**
 * "At least one energy hatch", "at most one maintenance hatch": counts blocks by {@link Match#kind()}. With several kinds, blocks
 * of any of them count together; the first is the usual one, which builders place and material lists show.
 */
public record CountLimit(List<String> kinds, int min, int max) {
    public CountLimit {
        kinds = List.copyOf(kinds);
        if (kinds.isEmpty()) throw new IllegalArgumentException("no kinds");
    }

    public String kind() {
        return kinds.get(0);
    }
}
