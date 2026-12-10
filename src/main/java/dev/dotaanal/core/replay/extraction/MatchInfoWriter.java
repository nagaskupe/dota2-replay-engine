package dev.dotaanal.core.replay.extraction;

import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.dotaanal.core.replay.ReplayReadException;
import dev.dotaanal.core.replay.TickClock;
import dev.dotaanal.event.schema.EventSchema;
import dev.dotaanal.model.match.ReplayMetadata;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/** Writes deterministic match metadata produced during the replay pass. */
public final class MatchInfoWriter {

    private final JsonMapper mapper = JsonMapper.builder().build();

    public Path write(ExtractionContext context, Path canonicalPath, boolean complete)
            throws ReplayReadException {
        Objects.requireNonNull(context, "context");
        Objects.requireNonNull(canonicalPath, "canonicalPath");
        Path target = complete ? canonicalPath.toAbsolutePath().normalize()
                : canonicalPath.toAbsolutePath().normalize().resolveSibling(
                        canonicalPath.getFileName().toString() + ".partial");
        ReplayMetadata metadata = context.headerMetadata().withContext(context.runtimeContext());
        TickClock clock = context.clock();

        ObjectNode root = mapper.createObjectNode();
        root.put("match_id", context.matchId());
        root.put("source_replay_id", metadata.sourceReplayId());
        putOptional(root, "map_name", metadata.mapName().orElse(null));
        putOptional(root, "build_number", metadata.buildNumber().orElse(null));
        putOptional(root, "engine_type", metadata.engineType().orElse(null));
        putOptional(root, "game_version", metadata.gameVersion().orElse(null));
        putOptional(root, "playback_ticks", metadata.playbackTicks().orElse(null));
        putOptional(root, "playback_time_seconds", metadata.playbackTimeSeconds().isPresent()
                ? metadata.playbackTimeSeconds().getAsDouble() : null);
        putOptional(root, "millis_per_tick", metadata.millisPerTick().isPresent()
                ? metadata.millisPerTick().getAsDouble() : null);
        putOptional(root, "last_tick", metadata.lastTick().isPresent()
                ? metadata.lastTick().get().value() : null);
        root.put("metadata_status", metadata.metadataStatus().name());
        root.put("schema_version", EventSchema.SCHEMA_VERSION);
        root.put("parser_version", EventSchema.PARSER_VERSION);
        root.put("event_count", context.sink().count());

        ObjectNode clockNode = root.putObject("clock");
        clockNode.put("calibrated", clock.isCalibrated());
        clockNode.put("header_validated", clock.isHeaderValidated());
        if (clock.isCalibrated()) {
            clockNode.put("ticks_per_second", clock.ticksPerSecond());
        } else {
            clockNode.putNull("ticks_per_second");
        }
        clockNode.put("note", clock.calibrationNote());
        clockNode.put("time_scale", "REPLAY_RELATIVE");
        clockNode.put("match_clock", "UNKNOWN");

        ArrayNode players = root.putArray("player_mapping");
        context.players().players().forEach(player -> {
            ObjectNode node = players.addObject();
            node.put("source2_player_id", player.playerId());
            node.put("slot", player.heroSlot().slot());
            node.put("team", player.heroSlot().team().jsonValue());
            node.put("hero_name", player.heroSlot().heroName());
            putOptional(node, "account_id", player.accountId() >= 0 ? player.accountId() : null);
            putOptional(node, "display_name", player.displayName());
        });

        ObjectNode itemState = root.putObject("item_state");
        itemState.put("slot_semantics", "UNKNOWN");
        itemState.put("note", "raw m_hItems.N indices; inventory/backpack/stash mapping is not confirmed");
        ArrayNode snapshots = itemState.putArray("snapshots");
        context.items().snapshots().forEach(snapshot -> {
            ObjectNode node = snapshots.addObject();
            node.put("tick", snapshot.tick().value());
            node.put("slot", snapshot.player().slot());
            node.put("team", snapshot.player().team().jsonValue());
            node.put("item_slot_index", snapshot.slotIndex());
            node.put("item_name", snapshot.itemName());
            node.put("entity_handle", snapshot.entityHandle());
        });

        try {
            Path parent = target.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(target, mapper.writeValueAsString(root) + "\n", StandardCharsets.UTF_8);
            return target;
        } catch (IOException e) {
            throw new ReplayReadException("cannot write match info " + target + ": " + e.getMessage(), e);
        }
    }

    private static void putOptional(ObjectNode node, String field, String value) {
        if (value == null) {
            node.putNull(field);
        } else {
            node.put(field, value);
        }
    }

    private static void putOptional(ObjectNode node, String field, Integer value) {
        if (value == null) {
            node.putNull(field);
        } else {
            node.put(field, value);
        }
    }

    private static void putOptional(ObjectNode node, String field, Long value) {
        if (value == null) {
            node.putNull(field);
        } else {
            node.put(field, value);
        }
    }

    private static void putOptional(ObjectNode node, String field, Double value) {
        if (value == null) {
            node.putNull(field);
        } else {
            node.put(field, value);
        }
    }
}
