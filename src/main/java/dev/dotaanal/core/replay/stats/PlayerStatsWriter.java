package dev.dotaanal.core.replay.stats;

import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.dotaanal.core.replay.ReplayReadException;
import dev.dotaanal.model.match.MatchPlayerStats;
import dev.dotaanal.model.match.PlayerStatsSnapshot;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** Writes {@code <match>.player_stats.json}; UNKNOWN is a string, never 0. */
public final class PlayerStatsWriter {

    private static final String UNKNOWN = "UNKNOWN";

    private final JsonMapper mapper = JsonMapper.builder().build();

    public Path write(MatchPlayerStats stats, Path canonicalPath, boolean complete)
            throws ReplayReadException {
        if (stats == null || canonicalPath == null) {
            return null;
        }
        Path target = complete ? canonicalPath.toAbsolutePath().normalize()
                : canonicalPath.toAbsolutePath().normalize().resolveSibling(
                        canonicalPath.getFileName().toString() + ".partial");

        ObjectNode root = mapper.createObjectNode();
        root.put("schema_version", MatchPlayerStats.SCHEMA_VERSION);
        root.put("match_id", stats.matchId());
        root.put("source", MatchPlayerStats.SOURCE);

        ObjectNode result = root.putObject("result");
        put(result, "game_winner", stats.gameWinner());
        result.put("status", stats.gameWinner() != null ? "OBSERVED" : UNKNOWN);

        ObjectNode duration = root.putObject("duration");
        put(duration, "seconds", stats.durationSeconds());
        duration.put("status", stats.durationSeconds() != null ? "OBSERVED" : UNKNOWN);
        duration.put("method", stats.durationMethod());

        ArrayNode players = root.putArray("players");
        for (PlayerStatsSnapshot player : stats.players()) {
            ObjectNode node = players.addObject();
            node.put("slot", player.slot());
            node.put("team", player.team());
            node.put("hero_name", player.heroName());
            put(node, "account_id", player.accountId());
            put(node, "kills", player.kills());
            put(node, "deaths", player.deaths());
            put(node, "assists", player.assists());
            put(node, "level", player.level());
            put(node, "net_worth", player.netWorth());
            put(node, "total_earned_gold", player.totalEarnedGold());
            put(node, "total_earned_xp", player.totalEarnedXp());
            put(node, "last_hits", player.lastHits());
            put(node, "denies", player.denies());
            put(node, "gpm", player.gpm());
            put(node, "xpm", player.xpm());
            put(node, "hero_damage", player.heroDamage());
            put(node, "tower_damage", player.towerDamage());
            put(node, "healing", player.healing());
            put(node, "observer_wards_placed", player.observerWardsPlaced());
            put(node, "sentry_wards_placed", player.sentryWardsPlaced());
            put(node, "wards_purchased", player.wardsPurchased());
            put(node, "wards_destroyed", player.wardsDestroyed());
            put(node, "creeps_stacked", player.creepsStacked());
            put(node, "camps_stacked", player.campsStacked());
            put(node, "rune_pickups", player.runePickups());
            put(node, "tp_scrolls_purchased", player.tpScrollsPurchased());
            if (player.win() == null) {
                node.put("win", UNKNOWN);
            } else {
                node.put("win", player.win());
            }
        }

        ArrayNode limitations = root.putArray("limitations");
        stats.limitations().forEach(limitations::add);

        try {
            Path parent = target.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(target, mapper.writerWithDefaultPrettyPrinter()
                    .writeValueAsString(root) + "\n", StandardCharsets.UTF_8);
            return target;
        } catch (IOException e) {
            throw new ReplayReadException("cannot write player stats " + target + ": "
                    + e.getMessage(), e);
        }
    }

    private static void put(ObjectNode node, String field, Integer value) {
        if (value == null) {
            node.put(field, UNKNOWN);
        } else {
            node.put(field, value);
        }
    }

    private static void put(ObjectNode node, String field, Long value) {
        if (value == null) {
            node.put(field, UNKNOWN);
        } else {
            node.put(field, value);
        }
    }

    static String formatNumber(double value) {
        return String.format(Locale.ROOT, "%.0f", value);
    }
}
