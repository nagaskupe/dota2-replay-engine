package dev.dotaanal.model.match;

import java.util.Objects;

/**
 * One player's end-of-match facts read from replay entities (P3).
 *
 * <p>{@code null} means "not confirmed" and is written as {@code UNKNOWN};
 * it is never replaced by zero.
 */
public record PlayerStatsSnapshot(
        int slot,
        String team,
        String heroName,
        Long accountId,
        Integer kills,
        Integer deaths,
        Integer assists,
        Integer level,
        Integer netWorth,
        Long totalEarnedGold,
        Long totalEarnedXp,
        Integer lastHits,
        Integer denies,
        Integer gpm,
        Integer xpm,
        Integer heroDamage,
        Integer towerDamage,
        Integer healing,
        Integer observerWardsPlaced,
        Integer sentryWardsPlaced,
        Integer wardsPurchased,
        Integer wardsDestroyed,
        Integer creepsStacked,
        Integer campsStacked,
        Integer runePickups,
        Integer tpScrollsPurchased,
        Boolean win) {

    public PlayerStatsSnapshot {
        if (slot < 0 || slot > 9) {
            throw new IllegalArgumentException("slot must be within 0..9: " + slot);
        }
        Objects.requireNonNull(team, "team");
        Objects.requireNonNull(heroName, "heroName");
    }
}
