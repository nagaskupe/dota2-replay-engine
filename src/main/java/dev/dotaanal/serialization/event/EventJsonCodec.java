package dev.dotaanal.serialization.event;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.dotaanal.event.schema.EventSchema;
import dev.dotaanal.model.event.AbilityEvent;
import dev.dotaanal.model.event.DamageEvent;
import dev.dotaanal.model.event.DeathEvent;
import dev.dotaanal.model.event.EventIdFormat;
import dev.dotaanal.model.event.EventSource;
import dev.dotaanal.model.event.EventType;
import dev.dotaanal.model.event.GameEvent;
import dev.dotaanal.model.event.ObjectiveEvent;
import dev.dotaanal.model.event.PositionSample;
import dev.dotaanal.model.event.PurchaseEvent;
import dev.dotaanal.model.event.WardEvent;
import dev.dotaanal.model.match.HeroSlot;
import dev.dotaanal.model.match.Team;
import dev.dotaanal.model.spatial.Vec2;
import dev.dotaanal.model.time.ReplayTime;
import dev.dotaanal.model.time.Tick;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Jackson-based codec for the event envelope (blueprint §5.6) and JSONL files
 * (§8.1). The domain model stays plain Java; all JSON concerns live here.
 */
public final class EventJsonCodec {

    public static final String FIELD_SCHEMA_VERSION = "schema_version";
    public static final String FIELD_PARSER_VERSION = "parser_version";
    public static final String FIELD_MATCH_ID = "match_id";
    public static final String FIELD_EVENT_ID = "event_id";
    public static final String FIELD_EVENT_TYPE = "event_type";
    public static final String FIELD_TICK = "tick";
    public static final String FIELD_GAME_TIME_SECONDS = "game_time_seconds";
    public static final String FIELD_SOURCE = "source";
    public static final String FIELD_DATA = "data";

    private static final List<String> REQUIRED_FIELDS = List.of(
            FIELD_SCHEMA_VERSION, FIELD_PARSER_VERSION, FIELD_MATCH_ID, FIELD_EVENT_ID,
            FIELD_EVENT_TYPE, FIELD_TICK, FIELD_GAME_TIME_SECONDS, FIELD_SOURCE, FIELD_DATA);

    private static final JsonMapper MAPPER = JsonMapper.builder()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    public String toJson(GameEvent event) {
        if (event == null) {
            throw new IllegalArgumentException("event is null");
        }
        ObjectNode root = MAPPER.createObjectNode();
        root.put(FIELD_SCHEMA_VERSION, EventSchema.SCHEMA_VERSION);
        root.put(FIELD_PARSER_VERSION, EventSchema.PARSER_VERSION);
        root.put(FIELD_MATCH_ID, event.matchId());
        root.put(FIELD_EVENT_ID, event.eventId());
        root.put(FIELD_EVENT_TYPE, event.eventType().jsonValue());
        putTick(root, event.tick());
        putReplayTime(root, event.gameTime());
        root.put(FIELD_SOURCE, event.source().jsonValue());
        root.set(FIELD_DATA, MAPPER.valueToTree(payloadOf(event)));
        try {
            return MAPPER.writeValueAsString(root);
        } catch (JsonProcessingException e) {
            throw new EventSerializationException("cannot serialize event " + event.eventId(), e);
        }
    }

    public GameEvent fromJson(String json) {
        JsonNode root;
        try {
            root = MAPPER.readTree(json);
        } catch (JsonProcessingException e) {
            throw new EventSerializationException("malformed event JSON", e);
        }
        validateEnvelope(root);
        String eventId = root.get(FIELD_EVENT_ID).asText();
        long matchId = root.get(FIELD_MATCH_ID).asLong();
        Tick tick = parseTick(root.get(FIELD_TICK));
        ReplayTime gameTime = parseReplayTime(root.get(FIELD_GAME_TIME_SECONDS));
        EventSource source = EventSource.fromJsonValue(root.get(FIELD_SOURCE).asText());
        EventType type = EventType.fromJsonValue(root.get(FIELD_EVENT_TYPE).asText());
        JsonNode data = root.get(FIELD_DATA);
        try {
            return switch (type) {
                case DEATH -> parseDeath(eventId, matchId, tick, gameTime, source, data);
                case PURCHASE -> parsePurchase(eventId, matchId, tick, gameTime, source, data);
                case DAMAGE -> parseDamage(eventId, matchId, tick, gameTime, source, data);
                case ABILITY -> parseAbility(eventId, matchId, tick, gameTime, source, data);
                case POSITION_SAMPLE -> parsePositionSample(eventId, matchId, tick, gameTime, source, data);
                case WARD -> parseWard(eventId, matchId, tick, gameTime, source, data);
                case OBJECTIVE -> parseObjective(eventId, matchId, tick, gameTime, source, data);
            };
        } catch (EventSerializationException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new EventSerializationException("invalid payload for event " + eventId, e);
        }
    }

    public void writeJsonl(Path path, Collection<? extends GameEvent> events) {
        if (path == null) {
            throw new IllegalArgumentException("path is null");
        }
        if (events == null) {
            throw new IllegalArgumentException("events is null");
        }
        try {
            Path parent = path.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (BufferedWriter writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                for (GameEvent event : events) {
                    writer.write(toJson(event));
                    writer.write('\n');
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("cannot write JSONL: " + path, e);
        }
    }

    public List<GameEvent> readJsonl(Path path) {
        if (path == null) {
            throw new IllegalArgumentException("path is null");
        }
        List<String> lines;
        try {
            lines = Files.readAllLines(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read JSONL: " + path, e);
        }
        List<GameEvent> events = new ArrayList<>(lines.size());
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index);
            if (line.isBlank()) {
                throw new EventSerializationException("blank line at JSONL line " + (index + 1));
            }
            try {
                events.add(fromJson(line));
            } catch (EventSerializationException e) {
                throw new EventSerializationException(
                        "invalid JSONL line " + (index + 1) + ": " + e.getMessage(), e);
            }
        }
        return events;
    }

    /** Validates a single envelope before payload decoding. */
    public static void validateEnvelope(JsonNode root) {
        if (root == null || !root.isObject()) {
            throw new EventSerializationException("event envelope must be a JSON object");
        }
        for (String field : REQUIRED_FIELDS) {
            if (!root.has(field)) {
                throw new EventSerializationException("missing required envelope field: " + field);
            }
        }
        JsonNode schema = root.get(FIELD_SCHEMA_VERSION);
        if (!schema.isInt() || schema.intValue() != EventSchema.SCHEMA_VERSION) {
            throw new EventSerializationException("unsupported schema_version: " + schema);
        }
        JsonNode parser = root.get(FIELD_PARSER_VERSION);
        if (!parser.isTextual() || parser.asText().isBlank()) {
            throw new EventSerializationException("parser_version must be a non-blank string");
        }
        JsonNode matchId = root.get(FIELD_MATCH_ID);
        if (!matchId.isIntegralNumber() || !matchId.canConvertToLong() || matchId.longValue() <= 0) {
            throw new EventSerializationException("match_id must be a positive integer");
        }
        JsonNode eventId = root.get(FIELD_EVENT_ID);
        if (!eventId.isTextual() || !EventIdFormat.isValid(eventId.asText())) {
            throw new EventSerializationException("invalid event_id: " + eventId);
        }
        requireKnownEnum(root, FIELD_EVENT_TYPE, EventType::fromJsonValue);
        requireKnownEnum(root, FIELD_SOURCE, EventSource::fromJsonValue);
        JsonNode tick = root.get(FIELD_TICK);
        if (!tick.isNull() && (!tick.isIntegralNumber() || !tick.canConvertToLong() || tick.longValue() < 0)) {
            throw new EventSerializationException("tick must be null or a non-negative integer");
        }
        JsonNode time = root.get(FIELD_GAME_TIME_SECONDS);
        if (!time.isNull() && (!time.isNumber()
                || !Double.isFinite(time.doubleValue()) || time.doubleValue() < 0.0)) {
            throw new EventSerializationException("game_time_seconds must be null or a finite non-negative number");
        }
        if (!root.get(FIELD_DATA).isObject()) {
            throw new EventSerializationException("data must be a JSON object");
        }
    }

    /**
     * Builds the normalized payload as a plain map. Shared by the serializer and
     * the Event ID generator so the hashed payload is exactly what is written.
     */
    public static Map<String, Object> payloadOf(GameEvent event) {
        return switch (event) {
            case DeathEvent death -> {
                Map<String, Object> data = new LinkedHashMap<>();
                putHero(data, "victim", death.victim());
                putOptionalHero(data, "killer", death.killer());
                data.put("position", positionOf(death.position()));
                yield data;
            }
            case PurchaseEvent purchase -> {
                Map<String, Object> data = new LinkedHashMap<>();
                putHero(data, "player", purchase.player());
                data.put("item", purchase.itemName());
                data.put("cost", purchase.cost());
                yield data;
            }
            case DamageEvent damage -> {
                Map<String, Object> data = new LinkedHashMap<>();
                putOptionalHero(data, "attacker", damage.attacker());
                putHero(data, "victim", damage.victim());
                data.put("amount", damage.amount());
                data.put("damage_type", damage.damageType());
                data.put("ability_name", damage.abilityName().orElse(null));
                yield data;
            }
            case AbilityEvent ability -> {
                Map<String, Object> data = new LinkedHashMap<>();
                putHero(data, "player", ability.player());
                data.put("ability_name", ability.abilityName());
                data.put("event_kind", ability.kind().jsonValue());
                yield data;
            }
            case PositionSample sample -> {
                Map<String, Object> data = new LinkedHashMap<>();
                putHero(data, "player", sample.player());
                data.put("position", positionOf(sample.position()));
                data.put("health", sample.health());
                data.put("max_health", sample.maxHealth());
                yield data;
            }
            case WardEvent ward -> {
                Map<String, Object> data = new LinkedHashMap<>();
                putHero(data, "player", ward.player());
                data.put("ward_type", ward.wardType().jsonValue());
                data.put("action", ward.action().jsonValue());
                data.put("position", positionOf(ward.position()));
                yield data;
            }
            case ObjectiveEvent objective -> {
                Map<String, Object> data = new LinkedHashMap<>();
                data.put("objective", objective.objectiveName());
                data.put("team", objective.team().jsonValue());
                data.put("action", objective.action().jsonValue());
                data.put("position", positionOf(objective.position()));
                yield data;
            }
        };
    }

    private static void requireKnownEnum(JsonNode root, String field, java.util.function.Consumer<String> parser) {
        JsonNode node = root.get(field);
        if (!node.isTextual()) {
            throw new EventSerializationException(field + " must be a string");
        }
        try {
            parser.accept(node.asText());
        } catch (IllegalArgumentException e) {
            throw new EventSerializationException("invalid " + field + ": " + node.asText(), e);
        }
    }

    private static void putTick(ObjectNode root, Tick tick) {
        if (tick.isKnown()) {
            root.put(FIELD_TICK, tick.value());
        } else {
            root.putNull(FIELD_TICK);
        }
    }

    private static void putReplayTime(ObjectNode root, ReplayTime time) {
        if (time.isKnown()) {
            root.put(FIELD_GAME_TIME_SECONDS, time.seconds());
        } else {
            root.putNull(FIELD_GAME_TIME_SECONDS);
        }
    }

    private static Tick parseTick(JsonNode node) {
        return node.isNull() ? Tick.UNKNOWN : Tick.of(node.longValue());
    }

    private static ReplayTime parseReplayTime(JsonNode node) {
        return node.isNull() ? ReplayTime.UNKNOWN : ReplayTime.ofSeconds(node.doubleValue());
    }

    private static DeathEvent parseDeath(String id, long matchId, Tick tick, ReplayTime time,
                                         EventSource source, JsonNode data) {
        return new DeathEvent(id, matchId, tick, time, source,
                hero(data, "victim"), optionalHero(data, "killer"), position(data, "position"));
    }

    private static PurchaseEvent parsePurchase(String id, long matchId, Tick tick, ReplayTime time,
                                               EventSource source, JsonNode data) {
        return new PurchaseEvent(id, matchId, tick, time, source,
                hero(data, "player"), text(data, "item"), integral(data, "cost"));
    }

    private static DamageEvent parseDamage(String id, long matchId, Tick tick, ReplayTime time,
                                           EventSource source, JsonNode data) {
        return new DamageEvent(id, matchId, tick, time, source,
                optionalHero(data, "attacker"), hero(data, "victim"), integral(data, "amount"),
                text(data, "damage_type"), optionalText(data, "ability_name"));
    }

    private static AbilityEvent parseAbility(String id, long matchId, Tick tick, ReplayTime time,
                                             EventSource source, JsonNode data) {
        return new AbilityEvent(id, matchId, tick, time, source,
                hero(data, "player"), text(data, "ability_name"),
                AbilityEvent.Kind.fromJsonValue(text(data, "event_kind")));
    }

    private static PositionSample parsePositionSample(String id, long matchId, Tick tick, ReplayTime time,
                                                      EventSource source, JsonNode data) {
        return new PositionSample(id, matchId, tick, time, source,
                hero(data, "player"), position(data, "position"),
                number(data, "health"), number(data, "max_health"));
    }

    private static WardEvent parseWard(String id, long matchId, Tick tick, ReplayTime time,
                                       EventSource source, JsonNode data) {
        return new WardEvent(id, matchId, tick, time, source,
                hero(data, "player"),
                WardEvent.WardType.fromJsonValue(text(data, "ward_type")),
                WardEvent.Action.fromJsonValue(text(data, "action")),
                position(data, "position"));
    }

    private static ObjectiveEvent parseObjective(String id, long matchId, Tick tick, ReplayTime time,
                                                 EventSource source, JsonNode data) {
        return new ObjectiveEvent(id, matchId, tick, time, source,
                text(data, "objective"), Team.fromJsonValue(text(data, "team")),
                ObjectiveEvent.Action.fromJsonValue(text(data, "action")),
                position(data, "position"));
    }

    private static void putHero(Map<String, Object> data, String prefix, HeroSlot slot) {
        data.put(prefix + "_slot", slot.slot());
        data.put(prefix + "_team", slot.team().jsonValue());
        data.put(prefix + "_hero", slot.heroName());
    }

    private static void putOptionalHero(Map<String, Object> data, String prefix, Optional<HeroSlot> slot) {
        if (slot.isPresent()) {
            putHero(data, prefix, slot.get());
        } else {
            data.put(prefix + "_slot", null);
            data.put(prefix + "_team", null);
            data.put(prefix + "_hero", null);
        }
    }

    private static Map<String, Object> positionOf(Vec2 position) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("x", position.x());
        data.put("y", position.y());
        return data;
    }

    private static JsonNode required(JsonNode data, String field) {
        JsonNode node = data.get(field);
        if (node == null || node.isNull()) {
            throw new EventSerializationException("missing payload field: " + field);
        }
        return node;
    }

    private static String text(JsonNode data, String field) {
        JsonNode node = required(data, field);
        if (!node.isTextual() || node.asText().isBlank()) {
            throw new EventSerializationException("payload field " + field + " must be a non-blank string");
        }
        return node.asText().trim();
    }

    private static Optional<String> optionalText(JsonNode data, String field) {
        JsonNode node = data.get(field);
        if (node == null || node.isNull()) {
            return Optional.empty();
        }
        if (!node.isTextual() || node.asText().isBlank()) {
            throw new EventSerializationException("payload field " + field + " must be a string or null");
        }
        return Optional.of(node.asText().trim());
    }

    private static long integral(JsonNode data, String field) {
        JsonNode node = required(data, field);
        if (!node.isIntegralNumber() || !node.canConvertToLong()) {
            throw new EventSerializationException("payload field " + field + " must be an integer");
        }
        return node.longValue();
    }

    private static double number(JsonNode data, String field) {
        JsonNode node = required(data, field);
        if (!node.isNumber() || !Double.isFinite(node.doubleValue())) {
            throw new EventSerializationException("payload field " + field + " must be a finite number");
        }
        return node.doubleValue();
    }

    private static Vec2 position(JsonNode data, String field) {
        JsonNode node = required(data, field);
        if (!node.isObject()) {
            throw new EventSerializationException("payload field " + field + " must be an object");
        }
        return new Vec2(number(node, "x"), number(node, "y"));
    }

    private static HeroSlot hero(JsonNode data, String prefix) {
        long rawSlot = integral(data, prefix + "_slot");
        if (rawSlot < Integer.MIN_VALUE || rawSlot > Integer.MAX_VALUE) {
            throw new EventSerializationException("payload field " + prefix + "_slot is out of range");
        }
        int slot = (int) rawSlot;
        String heroName = text(data, prefix + "_hero");
        JsonNode teamNode = data.get(prefix + "_team");
        Team team = teamNode == null || teamNode.isNull()
                ? inferTeam(slot)
                : Team.fromJsonValue(text(data, prefix + "_team"));
        return new HeroSlot(slot, team, heroName);
    }

    private static Optional<HeroSlot> optionalHero(JsonNode data, String prefix) {
        JsonNode slotNode = data.get(prefix + "_slot");
        if (slotNode == null || slotNode.isNull()) {
            requireAbsentOrNull(data, prefix + "_team");
            requireAbsentOrNull(data, prefix + "_hero");
            return Optional.empty();
        }
        return Optional.of(hero(data, prefix));
    }

    private static void requireAbsentOrNull(JsonNode data, String field) {
        JsonNode node = data.get(field);
        if (node != null && !node.isNull()) {
            throw new EventSerializationException("payload field " + field + " must be null when slot is null");
        }
    }

    private static Team inferTeam(int slot) {
        return slot <= 4 ? Team.RADIANT : Team.DIRE;
    }
}
