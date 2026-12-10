package dev.dotaanal.core.replay.processors;

import dev.dotaanal.core.replay.extraction.ExtractionContext;
import dev.dotaanal.core.replay.extraction.ExtractionProcessor;
import dev.dotaanal.core.replay.extraction.HeroStateRegistry;
import dev.dotaanal.core.replay.extraction.Source2Coordinates;
import dev.dotaanal.model.match.HeroSlot;
import dev.dotaanal.model.spatial.Vec2;
import dev.dotaanal.model.time.Tick;
import skadistats.clarity.event.Insert;
import skadistats.clarity.model.Entity;
import skadistats.clarity.model.FieldPath;
import skadistats.clarity.processor.entities.Entities;
import skadistats.clarity.processor.entities.OnEntityCreated;
import skadistats.clarity.processor.entities.OnEntityPropertyChanged;
import skadistats.clarity.processor.entities.UsesEntities;
import skadistats.clarity.processor.reader.OnTickEnd;
import skadistats.clarity.processor.runner.Context;

import java.util.Map;
import java.util.Optional;

/** Periodically samples canonical hero entities (blueprint §7.7). */
@UsesEntities
public final class PositionSamplerProcessor implements ExtractionProcessor {

    private static final String HERO_CLASS_PREFIX = "CDOTA_Unit_Hero_";

    @Insert
    private Context clarity;

    private final ExtractionContext extraction;
    private long nextSampleTick = -1L;

    public PositionSamplerProcessor(ExtractionContext extraction) {
        this.extraction = extraction;
    }

    @OnEntityCreated
    public void onEntityCreated(Entity entity) {
        if (entity.getDtClass().getDtName().startsWith(HERO_CLASS_PREFIX)) {
            track(entity);
            update(entity);
        }
    }

    @OnEntityPropertyChanged(classPattern = "CDOTA_Unit_Hero_.*",
            propertyPattern = "CBodyComponent\\..*|m_iHealth|m_iMaxHealth|m_iPlayerID")
    public void onHeroChanged(Entity entity, FieldPath fieldPath) {
        if (entity.getDtClass().getDtName().startsWith(HERO_CLASS_PREFIX)) {
            track(entity);
            update(entity);
        }
    }

    @OnTickEnd
    public void onTickEnd(boolean synthetic) {
        if (synthetic || clarity == null) {
            return;
        }
        int tickValue = clarity.getTick();
        extraction.updateRuntime(
                clarity.getEngineType() == null ? null : clarity.getEngineType().toString(),
                clarity.getBuildNumber(),
                clarity.getGameVersion(),
                clarity.getMillisPerTick(),
                tickValue > 0 ? Tick.of(tickValue) : null);
        if (tickValue < 0) {
            return;
        }
        long tick = tickValue;
        long interval = samplingIntervalTicks();
        if (nextSampleTick < 0L) {
            nextSampleTick = tick + interval;
            return;
        }
        if (tick < nextSampleTick) {
            return;
        }
        nextSampleTick = tick + interval;
        sample(Tick.of(tick));
    }

    private long samplingIntervalTicks() {
        double ticksPerSecond = extraction.clock().isCalibrated()
                ? extraction.clock().ticksPerSecond() : 30.0;
        return Math.max(1L, Math.round(extraction.positionSamplingSeconds() * ticksPerSecond));
    }

    private void sample(Tick tick) {
        for (Map.Entry<Integer, HeroSlot> entry : extraction.heroes().boundPlayers().entrySet()) {
            Optional<HeroStateRegistry.HeroObservation> latest = extraction.heroes().latest(entry.getKey());
            latest.filter(observation -> observation.tick().isKnown()).ifPresent(observation ->
                    extraction.events().position(tick, entry.getValue(), observation.position(),
                            observation.health(), observation.maxHealth()));
            if (latest.isEmpty() || !latest.get().tick().isKnown()) {
                extraction.diagnostics().increment("positions.skipped_without_state");
            }
        }
    }

    private void track(Entity entity) {
        int playerId = intProp(entity, "m_iPlayerID", -1);
        if (playerId >= 0 && playerId % 2 == 0) {
            extraction.heroes().trackEntity(playerId, entity.getIndex(), entity.getSerial());
        }
    }

    private void update(Entity entity) {
        int playerId = intProp(entity, "m_iPlayerID", -1);
        if (!extraction.heroes().isCanonical(playerId, entity.getIndex(), entity.getSerial())) {
            return;
        }
        Optional<Vec2> position = Source2Coordinates.fromBody(
                intProp(entity, "CBodyComponent.m_cellX", Integer.MIN_VALUE),
                intProp(entity, "CBodyComponent.m_cellY", Integer.MIN_VALUE),
                floatProp(entity, "CBodyComponent.m_vecX", Float.NaN),
                floatProp(entity, "CBodyComponent.m_vecY", Float.NaN));
        if (position.isEmpty()) {
            extraction.diagnostics().increment("positions.invalid_entity_state");
            return;
        }
        int tickValue = clarity != null ? clarity.getTick() : -1;
        extraction.heroes().update(playerId, position.get(),
                intProp(entity, "m_iHealth", -1),
                intProp(entity, "m_iMaxHealth", -1),
                tickValue > 0 ? Tick.of(tickValue) : Tick.UNKNOWN);
    }

    private static int intProp(Entity entity, String name, int fallback) {
        try {
            return entity.hasProperty(name) ? entity.getInt(name) : fallback;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static float floatProp(Entity entity, String name, float fallback) {
        try {
            return entity.hasProperty(name) ? entity.getFloat(name) : fallback;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    @Override
    public void finish(ExtractionContext context) {
        context.diagnostics().complete("PositionSamplerProcessor");
    }
}
