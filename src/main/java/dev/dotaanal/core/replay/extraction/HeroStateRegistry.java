package dev.dotaanal.core.replay.extraction;

import dev.dotaanal.model.match.HeroSlot;
import dev.dotaanal.model.spatial.Vec2;
import dev.dotaanal.model.time.Tick;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** Latest known domain state of each hero, keyed by Source 2 player id. */
public final class HeroStateRegistry {

    public record EntityKey(int index, int serial) {
    }

    public record HeroObservation(HeroSlot player, Tick tick, Vec2 position, double health, double maxHealth) {
        public HeroObservation {
            Objects.requireNonNull(tick, "tick");
            Objects.requireNonNull(position, "position");
        }
    }

    private static final class State {
        private final int playerId;
        private EntityKey entityKey;
        private HeroSlot player;
        private Tick tick = Tick.UNKNOWN;
        private Vec2 position;
        private double health = Double.NaN;
        private double maxHealth = Double.NaN;

        private State(int playerId) {
            this.playerId = playerId;
        }
    }

    private final ParserDiagnostics diagnostics;
    private final Map<Integer, State> states = new LinkedHashMap<>();

    public HeroStateRegistry(ParserDiagnostics diagnostics) {
        this.diagnostics = Objects.requireNonNull(diagnostics, "diagnostics");
    }

    /**
     * Remembers the first entity observed for a player. Later entities with the
     * same player id (clones, respawn replacements) are ignored for sampling.
     */
    public boolean trackEntity(int playerId, int index, int serial) {
        State state = states.computeIfAbsent(playerId, State::new);
        EntityKey candidate = new EntityKey(index, serial);
        if (state.entityKey == null) {
            state.entityKey = candidate;
            return true;
        }
        if (state.entityKey.equals(candidate)) {
            return true;
        }
        diagnostics.increment("hero.duplicate_entity_ignored");
        return false;
    }

    public boolean isCanonical(int playerId, int index, int serial) {
        State state = states.get(playerId);
        return state != null && state.entityKey != null
                && state.entityKey.equals(new EntityKey(index, serial));
    }

    public void bindSlot(int playerId, HeroSlot slot) {
        Objects.requireNonNull(slot, "slot");
        State state = states.computeIfAbsent(playerId, State::new);
        if (state.player == null) {
            state.player = slot;
        } else if (!state.player.equals(slot)) {
            diagnostics.warn("hero slot conflict for player id " + playerId
                    + ": " + state.player + " vs " + slot);
        }
    }

    public void update(int playerId, Vec2 position, double health, double maxHealth, Tick tick) {
        Objects.requireNonNull(position, "position");
        Objects.requireNonNull(tick, "tick");
        if (!Double.isFinite(health) || !Double.isFinite(maxHealth)
                || health < 0.0 || maxHealth < 0.0 || health > maxHealth) {
            diagnostics.increment("hero.invalid_state_ignored");
            return;
        }
        State state = states.computeIfAbsent(playerId, State::new);
        if (state.tick.isKnown() && tick.isKnown() && tick.compareTo(state.tick) < 0) {
            diagnostics.increment("hero.stale_state_ignored");
            return;
        }
        state.tick = tick;
        state.position = position;
        state.health = health;
        state.maxHealth = maxHealth;
    }

    public Optional<HeroObservation> latest(int playerId) {
        State state = states.get(playerId);
        if (state == null || state.player == null || state.position == null) {
            return Optional.empty();
        }
        return Optional.of(new HeroObservation(
                state.player, state.tick, state.position, state.health, state.maxHealth));
    }

    public Optional<HeroObservation> latest(HeroSlot player) {
        Objects.requireNonNull(player, "player");
        for (State state : states.values()) {
            if (player.equals(state.player) && state.position != null) {
                return Optional.of(new HeroObservation(
                        state.player, state.tick, state.position, state.health, state.maxHealth));
            }
        }
        return Optional.empty();
    }

    public Map<Integer, HeroSlot> boundPlayers() {
        Map<Integer, HeroSlot> result = new LinkedHashMap<>();
        states.forEach((id, state) -> {
            if (state.player != null) {
                result.put(id, state.player);
            }
        });
        return result;
    }

    public int knownPlayerCount() {
        return boundPlayers().size();
    }
}
