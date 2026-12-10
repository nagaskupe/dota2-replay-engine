package dev.dotaanal.model.match;

import java.util.List;
import java.util.Objects;

/**
 * Additive per-match artifact (ADR-032): result, duration and confirmed
 * per-player economy/combat facts.
 *
 * <p>This is not part of the canonical JSONL schema and does not change
 * {@code schema_version = 1}. {@code null} values mean UNKNOWN.
 */
public record MatchPlayerStats(
        long matchId,
        Integer gameWinner,
        Integer durationSeconds,
        String durationMethod,
        List<PlayerStatsSnapshot> players,
        List<String> limitations) {

    public static final int SCHEMA_VERSION = 1;
    public static final String SOURCE = "replay_entities";

    public static final String METHOD_LAST_COMBAT_MINUS_START =
            "last_combat_log_timestamp_minus_gamerules_game_start";
    public static final String METHOD_LAST_PLAYERSTATS_MINUS_START =
            "last_playerstats_timestamp_minus_gamerules_game_start";

    public MatchPlayerStats {
        if (matchId <= 0L) {
            throw new IllegalArgumentException("matchId must be > 0");
        }
        Objects.requireNonNull(durationMethod, "durationMethod");
        players = List.copyOf(players);
        limitations = List.copyOf(limitations);
    }

    public static MatchPlayerStats unknown(long matchId) {
        return new MatchPlayerStats(matchId, null, null, "UNKNOWN", List.of(),
                List.of("replay entities did not confirm player stats"));
    }

    public PlayerStatsSnapshot player(int slot) {
        for (PlayerStatsSnapshot player : players) {
            if (player.slot() == slot) {
                return player;
            }
        }
        return null;
    }
}
