package dev.dotaanal.event;

import dev.dotaanal.model.event.AbilityEvent;
import dev.dotaanal.model.event.DamageEvent;
import dev.dotaanal.model.event.DeathEvent;
import dev.dotaanal.model.event.EventSource;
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

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Synthetic events for Phase 2 tests; no replay fixtures required. */
public final class EventFixtures {

    public static final long MATCH_ID = 8_123_456_789L;

    public static final HeroSlot VICTIM = new HeroSlot(2, Team.RADIANT, "npc_dota_hero_wraith_king");
    public static final HeroSlot KILLER = new HeroSlot(7, Team.DIRE, "npc_dota_hero_phoenix");

    private EventFixtures() {
    }

    public static String id(int number) {
        return "evt_" + String.format(Locale.ROOT, "%064x", number);
    }

    public static List<GameEvent> all() {
        return List.of(
                death(1, 60L, 60.0),
                purchase(2, 61L, 61.0),
                damage(3, 62L, 62.0),
                ability(4, 63L, 63.0),
                positionSample(5, 64L, 64.0),
                ward(6, 65L, 65.0),
                objective(7, 66L, 66.0));
    }

    public static DeathEvent death(int number, long tick, double seconds) {
        return new DeathEvent(id(number), MATCH_ID, Tick.of(tick), ReplayTime.ofSeconds(seconds),
                EventSource.COMBAT_LOG, VICTIM, Optional.of(KILLER), new Vec2(1000.0, -1000.0));
    }

    public static PurchaseEvent purchase(int number, long tick, double seconds) {
        return new PurchaseEvent(id(number), MATCH_ID, Tick.of(tick), ReplayTime.ofSeconds(seconds),
                EventSource.ITEM_STATE, VICTIM, "item_black_king_bar", 4050L);
    }

    public static DamageEvent damage(int number, long tick, double seconds) {
        return new DamageEvent(id(number), MATCH_ID, Tick.of(tick), ReplayTime.ofSeconds(seconds),
                EventSource.COMBAT_LOG, Optional.of(KILLER), VICTIM, 320L, "physical",
                Optional.of("phoenix_fire_spirits"));
    }

    public static AbilityEvent ability(int number, long tick, double seconds) {
        return new AbilityEvent(id(number), MATCH_ID, Tick.of(tick), ReplayTime.ofSeconds(seconds),
                EventSource.COMBAT_LOG, VICTIM, "wraith_king_hellfire_blast", AbilityEvent.Kind.CAST);
    }

    public static PositionSample positionSample(int number, long tick, double seconds) {
        return new PositionSample(id(number), MATCH_ID, Tick.of(tick), ReplayTime.ofSeconds(seconds),
                EventSource.POSITION_SAMPLER, VICTIM, new Vec2(1000.0, -1000.0), 1500.0, 2000.0);
    }

    public static WardEvent ward(int number, long tick, double seconds) {
        return new WardEvent(id(number), MATCH_ID, Tick.of(tick), ReplayTime.ofSeconds(seconds),
                EventSource.ENTITY_STATE, VICTIM, WardEvent.WardType.OBSERVER,
                WardEvent.Action.PLACED, new Vec2(-500.0, 750.0));
    }

    public static ObjectiveEvent objective(int number, long tick, double seconds) {
        return new ObjectiveEvent(id(number), MATCH_ID, Tick.of(tick), ReplayTime.ofSeconds(seconds),
                EventSource.OBJECTIVE_STATE, "tower_top_t1", Team.DIRE,
                ObjectiveEvent.Action.DESTROYED, new Vec2(-1200.0, 1400.0));
    }
}
