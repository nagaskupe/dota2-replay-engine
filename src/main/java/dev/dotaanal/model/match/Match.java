package dev.dotaanal.model.match;

import dev.dotaanal.model.time.ReplayTime;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Normalized match metadata (blueprint §5.3).
 *
 * <p>{@code duration} is {@link ReplayTime}: replay-relative seconds confirmed
 * by ADR-004. It is not the Dota in-game clock, which stays {@code UNKNOWN}.
 */
public record Match(
        long matchId,
        String patch,
        ReplayTime duration,
        String gameMode,
        String winner,
        List<Player> players) {

    public static final String UNKNOWN_LABEL = "UNKNOWN";

    public Match {
        if (matchId <= 0) {
            throw new IllegalArgumentException("matchId must be > 0");
        }
        Objects.requireNonNull(patch, "patch");
        Objects.requireNonNull(duration, "duration");
        Objects.requireNonNull(gameMode, "gameMode");
        Objects.requireNonNull(winner, "winner");
        Objects.requireNonNull(players, "players");
        if (patch.isBlank()) {
            throw new IllegalArgumentException("patch must not be blank");
        }
        if (gameMode.isBlank()) {
            throw new IllegalArgumentException("gameMode must not be blank");
        }
        players = List.copyOf(players);
        Set<Integer> slots = new HashSet<>();
        for (Player player : players) {
            Objects.requireNonNull(player, "player");
            if (!slots.add(player.slot())) {
                throw new IllegalArgumentException("duplicate player slot: " + player.slot());
            }
        }
    }
}
