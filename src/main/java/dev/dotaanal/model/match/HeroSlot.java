package dev.dotaanal.model.match;

import java.util.Locale;
import java.util.Objects;

/**
 * A hero's normalized player slot inside one match.
 *
 * <p>The canonical domain range is {@code 0..9}: {@code 0..4} are Radiant and
 * {@code 5..9} are Dire. Raw Dota player slots ({@code 0..4} and
 * {@code 128..132}) are converted by {@link #fromDotaPlayerSlot(int, Team, String)}.
 * Keeping one compact range makes payload validation unambiguous without
 * treating an account ID as an entity identifier (blueprint §5.4).
 */
public record HeroSlot(int slot, Team team, String heroName) {

    public static final int MIN_SLOT = 0;
    public static final int MAX_SLOT = 9;

    public HeroSlot {
        Objects.requireNonNull(team, "team");
        Objects.requireNonNull(heroName, "heroName");
        String hero = heroName.trim();
        if (hero.isEmpty()) {
            throw new IllegalArgumentException("heroName must not be blank");
        }
        if (slot < MIN_SLOT || slot > MAX_SLOT) {
            throw new IllegalArgumentException("normalized slot must be 0..9, got " + slot);
        }
        boolean expectedRadiant = slot <= 4;
        if ((team == Team.RADIANT) != expectedRadiant) {
            throw new IllegalArgumentException("slot " + slot + " does not belong to " + team);
        }
        heroName = hero;
    }

    /** Converts a raw Dota player slot to the normalized domain range. */
    public static HeroSlot fromDotaPlayerSlot(int rawSlot, Team team, String heroName) {
        Objects.requireNonNull(team, "team");
        if (rawSlot >= 0 && rawSlot <= 4) {
            if (team != Team.RADIANT) {
                throw new IllegalArgumentException("raw slot " + rawSlot + " is Radiant only");
            }
            return new HeroSlot(rawSlot, team, heroName);
        }
        if (rawSlot >= 128 && rawSlot <= 132) {
            if (team != Team.DIRE) {
                throw new IllegalArgumentException("raw slot " + rawSlot + " is Dire only");
            }
            return new HeroSlot(rawSlot - 128 + 5, team, heroName);
        }
        throw new IllegalArgumentException("invalid raw Dota player slot: " + rawSlot);
    }

    /**
     * Converts a Source 2 {@code PlayerID_t} to the normalized domain range.
     *
     * <p>Real DEMs use even IDs: {@code 0,2,4,6,8} for Radiant and
     * {@code 10,12,14,16,18} for Dire. The odd value {@code 1} belongs to the
     * spectator controller and is deliberately rejected.
     */
    public static HeroSlot fromSource2PlayerId(int playerId, Team team, String heroName) {
        Objects.requireNonNull(team, "team");
        if (playerId < 0 || playerId % 2 != 0) {
            throw new IllegalArgumentException("invalid Source 2 player id: " + playerId);
        }
        int normalized = switch (team) {
            case RADIANT -> {
                if (playerId > 8) {
                    throw new IllegalArgumentException("Radiant Source 2 player id out of range: " + playerId);
                }
                yield playerId / 2;
            }
            case DIRE -> {
                if (playerId < 10 || playerId > 18) {
                    throw new IllegalArgumentException("Dire Source 2 player id out of range: " + playerId);
                }
                yield 5 + (playerId - 10) / 2;
            }
        };
        return new HeroSlot(normalized, team, heroName);
    }

    /** Returns the raw Dota player slot for interoperability with replay data. */
    public int dotaPlayerSlot() {
        return team == Team.RADIANT ? slot : 128 + (slot - 5);
    }

    public String normalizedHeroName() {
        return heroName.toLowerCase(Locale.ROOT);
    }
}
