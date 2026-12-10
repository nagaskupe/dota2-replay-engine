package dev.dotaanal.model.match;

import java.util.Objects;

/**
 * A player inside a match.
 *
 * <p>{@code accountId} is retained for identity linkage but is not the primary
 * internal identifier: analyzers should use {@link #heroSlot()} and the match
 * context (blueprint §5.4).
 */
public record Player(long accountId, HeroSlot heroSlot, String role) {

    public Player {
        if (accountId < 0) {
            throw new IllegalArgumentException("accountId must be >= 0");
        }
        Objects.requireNonNull(heroSlot, "heroSlot");
        Objects.requireNonNull(role, "role");
        String trimmedRole = role.trim();
        if (trimmedRole.isEmpty()) {
            throw new IllegalArgumentException("role must not be blank");
        }
        role = trimmedRole;
    }

    public int slot() {
        return heroSlot.slot();
    }

    public Team team() {
        return heroSlot.team();
    }

    public String heroName() {
        return heroSlot.heroName();
    }
}
