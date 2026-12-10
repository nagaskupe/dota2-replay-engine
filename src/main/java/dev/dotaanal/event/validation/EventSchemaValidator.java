package dev.dotaanal.event.validation;

import dev.dotaanal.model.event.AbilityEvent;
import dev.dotaanal.model.event.DamageEvent;
import dev.dotaanal.model.event.DeathEvent;
import dev.dotaanal.model.event.EventIdFormat;
import dev.dotaanal.model.event.GameEvent;
import dev.dotaanal.model.event.ObjectiveEvent;
import dev.dotaanal.model.event.PositionSample;
import dev.dotaanal.model.event.PurchaseEvent;
import dev.dotaanal.model.event.WardEvent;
import dev.dotaanal.model.match.HeroSlot;
import dev.dotaanal.model.spatial.Vec2;
import dev.dotaanal.serialization.event.EventJsonCodec;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Implements the Phase 2-applicable checks from blueprint §20.1.
 *
 * <p>Parser completion and data completeness require a real replay pass and
 * stay in Phase 3. All checks here operate on normalized domain events only.
 */
public final class EventSchemaValidator {

    /** Generous world-space bound; catches obviously corrupt coordinates. */
    public static final double MAX_ABS_COORDINATE = 10_000.0;

    private static final double TICK_TIME_TOLERANCE = 0.01;

    private final EventJsonCodec codec = new EventJsonCodec();

    public ValidationReport validate(List<? extends GameEvent> events) {
        List<String> errors = new ArrayList<>();
        List<String> warnings = new ArrayList<>();
        if (events == null || events.isEmpty()) {
            return new ValidationReport(errors, warnings);
        }

        long expectedMatchId = events.get(0).matchId();
        Set<String> eventIds = new HashSet<>();
        List<Double> tickTimeRatios = new ArrayList<>();
        long previousTick = -1L;
        double previousTime = -1.0;

        for (int index = 0; index < events.size(); index++) {
            GameEvent event = events.get(index);
            String label = "event[" + index + "] (" + event.eventId() + ")";

            if (event.matchId() != expectedMatchId) {
                errors.add(label + ": match_id " + event.matchId() + " differs from " + expectedMatchId);
            }
            if (!EventIdFormat.isValid(event.eventId())) {
                errors.add(label + ": malformed event_id");
            }
            if (!eventIds.add(event.eventId())) {
                errors.add(label + ": duplicate event_id");
            }
            validateSlots(event, label, errors);
            validatePositions(event, label, errors);
            validatePayload(event, label, errors);

            if (event.tick().isKnown() && event.gameTime().isKnown()) {
                long tick = event.tick().value();
                double time = event.gameTime().seconds();
                if (tick < previousTick || time < previousTime) {
                    errors.add(label + ": timeline is not monotonically increasing");
                }
                previousTick = tick;
                previousTime = time;
                if (tick > 0) {
                    tickTimeRatios.add(time / tick);
                }
            } else if (event.tick().isKnown() != event.gameTime().isKnown()) {
                warnings.add(label + ": only one of tick/replay time is UNKNOWN (ADR-004)");
            }
        }

        validateTickTimeRatios(tickTimeRatios, errors);
        return new ValidationReport(errors, warnings);
    }

    public ValidationReport validateJsonl(Path path) {
        try {
            return validate(codec.readJsonl(path));
        } catch (RuntimeException e) {
            return new ValidationReport(
                    List.of("file integrity: " + e.getMessage()), List.of());
        }
    }

    private static void validateTickTimeRatios(List<Double> ratios, List<String> errors) {
        if (ratios.size() < 2) {
            return;
        }
        List<Double> sorted = new ArrayList<>(ratios);
        Collections.sort(sorted);
        double median = sorted.get(sorted.size() / 2);
        if (median <= 0.0) {
            return;
        }
        for (int index = 0; index < ratios.size(); index++) {
            double deviation = Math.abs(ratios.get(index) - median) / median;
            if (deviation > TICK_TIME_TOLERANCE) {
                errors.add("event[" + index + "]: tick/time ratio deviates from stream median by "
                        + String.format(java.util.Locale.ROOT, "%.2f%%", deviation * 100.0));
            }
        }
    }

    private static void validateSlots(GameEvent event, String label, List<String> errors) {
        for (HeroSlot slot : slotsOf(event)) {
            if (slot.slot() < HeroSlot.MIN_SLOT || slot.slot() > HeroSlot.MAX_SLOT) {
                errors.add(label + ": invalid player slot " + slot.slot());
            }
            boolean shouldBeRadiant = slot.slot() <= 4;
            if ((slot.team().name().equals("RADIANT")) != shouldBeRadiant) {
                errors.add(label + ": slot/team mismatch for slot " + slot.slot());
            }
        }
    }

    private static void validatePositions(GameEvent event, String label, List<String> errors) {
        for (Vec2 position : positionsOf(event)) {
            if (!Double.isFinite(position.x()) || !Double.isFinite(position.y())
                    || Math.abs(position.x()) > MAX_ABS_COORDINATE
                    || Math.abs(position.y()) > MAX_ABS_COORDINATE) {
                errors.add(label + ": invalid position " + position);
            }
        }
    }

    private static void validatePayload(GameEvent event, String label, List<String> errors) {
        switch (event) {
            case PurchaseEvent purchase -> {
                if (purchase.itemName().isBlank() || purchase.cost() < 0) {
                    errors.add(label + ": invalid purchase payload");
                }
            }
            case DamageEvent damage -> {
                if (damage.amount() < 0 || damage.damageType().isBlank()) {
                    errors.add(label + ": invalid damage payload");
                }
            }
            case AbilityEvent ability -> {
                if (ability.abilityName().isBlank()) {
                    errors.add(label + ": invalid ability payload");
                }
            }
            case PositionSample sample -> {
                if (sample.health() < 0.0 || sample.maxHealth() < 0.0 || sample.health() > sample.maxHealth()) {
                    errors.add(label + ": invalid health values");
                }
            }
            case ObjectiveEvent objective -> {
                if (objective.objectiveName().isBlank()) {
                    errors.add(label + ": invalid objective payload");
                }
            }
            case DeathEvent ignored -> {
            }
            case WardEvent ignored -> {
            }
        }
    }

    private static List<HeroSlot> slotsOf(GameEvent event) {
        List<HeroSlot> slots = new ArrayList<>();
        switch (event) {
            case DeathEvent death -> {
                slots.add(death.victim());
                death.killer().ifPresent(slots::add);
            }
            case PurchaseEvent purchase -> slots.add(purchase.player());
            case DamageEvent damage -> {
                damage.attacker().ifPresent(slots::add);
                slots.add(damage.victim());
            }
            case AbilityEvent ability -> slots.add(ability.player());
            case PositionSample sample -> slots.add(sample.player());
            case WardEvent ward -> slots.add(ward.player());
            case ObjectiveEvent ignored -> {
            }
        }
        return slots;
    }

    private static List<Vec2> positionsOf(GameEvent event) {
        return switch (event) {
            case DeathEvent death -> List.of(death.position());
            case PositionSample sample -> List.of(sample.position());
            case WardEvent ward -> List.of(ward.position());
            case ObjectiveEvent objective -> List.of(objective.position());
            default -> List.of();
        };
    }
}
