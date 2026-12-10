package dev.dotaanal.model.match;

import java.util.List;
import java.util.Objects;
import java.util.OptionalInt;

/**
 * Result and roster confirmed by the DEM header ({@code CDemoFileInfo}).
 *
 * <p>{@code gameWinner} is the raw {@code game_winner} value: {@code 2} means
 * Radiant and {@code 3} Dire on the observed replays. An absent value stays
 * absent; it is never inferred from events.
 */
public record MatchResult(OptionalInt gameWinner, List<PlayerInfo> players) {

    public static final int RADIANT_TEAM = 2;
    public static final int DIRE_TEAM = 3;

    public MatchResult {
        Objects.requireNonNull(gameWinner, "gameWinner");
        players = List.copyOf(players);
    }

    public static MatchResult unknown() {
        return new MatchResult(OptionalInt.empty(), List.of());
    }

    public OptionalInt teamOf(long steamId) {
        return players.stream()
                .filter(player -> player.steamId() == steamId)
                .mapToInt(PlayerInfo::team)
                .findFirst();
    }

    /** {@code true}/{@code false} only when both the winner and the team are known. */
    public Boolean wonBy(long steamId) {
        if (gameWinner.isEmpty()) {
            return null;
        }
        OptionalInt team = teamOf(steamId);
        return team.isEmpty() ? null : gameWinner.getAsInt() == team.getAsInt();
    }

    public record PlayerInfo(long steamId, int team, String heroName, String playerName) {
        public PlayerInfo {
            Objects.requireNonNull(heroName, "heroName");
            Objects.requireNonNull(playerName, "playerName");
        }
    }
}
