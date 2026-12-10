package dev.dotaanal.core.replay.extraction;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import dev.dotaanal.core.replay.ReplayReadException;
import dev.dotaanal.core.replay.stats.TimelineCollector;
import dev.dotaanal.model.match.MatchPlayerStats;
import dev.dotaanal.model.match.PlayerStatsSnapshot;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Writes {@code <match>.timeline.json}: the game clock origin, pauses, players
 * per-minute economy and inventory, ultimates
 * and item activations. Account ids are 32-bit so JSON readers keep them exact.
 */
public final class TimelineWriter {

    private static final long STEAM_ID64_BASE = 76561197960265728L;

    private final ObjectMapper mapper = new ObjectMapper()
            .setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);

    public void write(TimelineCollector timeline, MatchPlayerStats stats, long matchId, Path target)
            throws ReplayReadException {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("schema_version", 2);
        root.put("match_id", matchId);
        root.put("game_start_seconds", timeline.startSeconds());
        root.put("pauses", timeline.pauses());
        root.put("duration_seconds", stats == null ? null : stats.durationSeconds());
        root.put("winner", stats == null ? null : team(stats.gameWinner()));
        root.put("players", stats == null ? List.of()
                : stats.players().stream().map(snapshot -> player(snapshot, timeline)).toList());
        root.put("samples", timeline.samples());
        root.put("item_uses", timeline.itemUses());
        try {
            Files.createDirectories(target.toAbsolutePath().getParent());
            Path pending = target.resolveSibling(target.getFileName() + ".tmp");
            mapper.writeValue(pending.toFile(), root);
            Files.move(pending, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new ReplayReadException("cannot write timeline: " + e.getMessage(), e);
        }
    }

    private static String team(Integer winner) {
        if (winner == null) {
            return null;
        }
        return winner == 2 ? "radiant" : winner == 3 ? "dire" : null;
    }

    private static Map<String, Object> player(PlayerStatsSnapshot snapshot, TimelineCollector timeline) {
        Map<String, Object> out = new LinkedHashMap<>();
        Long steam = snapshot.accountId();
        out.put("slot", snapshot.slot());
        out.put("account_id", steam == null || steam < STEAM_ID64_BASE ? null : steam - STEAM_ID64_BASE);
        out.put("team", snapshot.team());
        out.put("hero", snapshot.heroName());
        out.put("ultimate", timeline.ultimateOf(snapshot.slot()));
        return out;
    }
}
