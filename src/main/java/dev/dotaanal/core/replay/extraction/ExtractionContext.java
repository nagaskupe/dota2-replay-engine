package dev.dotaanal.core.replay.extraction;

import dev.dotaanal.core.replay.TickClock;
import dev.dotaanal.core.replay.sinks.EventSink;
import dev.dotaanal.model.match.ReplayContext;
import dev.dotaanal.model.match.ReplayMetadata;
import dev.dotaanal.model.time.Tick;

import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;

/** Immutable-per-pass state shared by extraction processors (no Clarity types). */
public final class ExtractionContext {

    private final long matchId;
    private final ReplayMetadata headerMetadata;
    private final ParserDiagnostics diagnostics;
    private final PlayerRegistry players;
    private final HeroStateRegistry heroes;
    private final ItemStateCollector items;
    private final EventSink sink;
    private final EventEmitter events;
    private final double positionSamplingSeconds;

    private volatile TickClock clock;
    private volatile String runtimeEngine;
    private volatile Integer runtimeBuild;
    private volatile Integer runtimeGameVersion;
    private volatile Tick runtimeLastTick;
    private volatile boolean runtimeUpdated;

    public ExtractionContext(long matchId, ReplayMetadata headerMetadata, EventSink sink,
                             ParserDiagnostics diagnostics, double positionSamplingSeconds) {
        if (matchId <= 0L) {
            throw new IllegalArgumentException("matchId must be > 0");
        }
        this.matchId = matchId;
        this.headerMetadata = Objects.requireNonNull(headerMetadata, "headerMetadata");
        this.sink = Objects.requireNonNull(sink, "sink");
        this.diagnostics = Objects.requireNonNull(diagnostics, "diagnostics");
        if (!Double.isFinite(positionSamplingSeconds) || positionSamplingSeconds <= 0.0) {
            throw new IllegalArgumentException("positionSamplingSeconds must be positive and finite");
        }
        this.positionSamplingSeconds = positionSamplingSeconds;
        this.players = new PlayerRegistry(diagnostics);
        this.heroes = new HeroStateRegistry(diagnostics);
        this.items = new ItemStateCollector(diagnostics);
        this.clock = TickClock.fromHeader(
                headerMetadata.playbackTicks().orElse(null),
                headerMetadata.playbackTimeSeconds().isPresent()
                        ? headerMetadata.playbackTimeSeconds().getAsDouble() : null);
        this.events = new EventEmitter(this);
    }

    public long matchId() {
        return matchId;
    }

    public ReplayMetadata headerMetadata() {
        return headerMetadata;
    }

    public ParserDiagnostics diagnostics() {
        return diagnostics;
    }

    public PlayerRegistry players() {
        return players;
    }

    public HeroStateRegistry heroes() {
        return heroes;
    }

    public ItemStateCollector items() {
        return items;
    }

    public EventSink sink() {
        return sink;
    }

    public EventEmitter events() {
        return events;
    }

    public double positionSamplingSeconds() {
        return positionSamplingSeconds;
    }

    public TickClock clock() {
        return clock;
    }

    /** Applies the runtime millis/tick once; the DEM header remains the cross-check. */
    public synchronized void updateRuntime(String engine, int build, int gameVersion,
                                           double millisPerTick, Tick lastTick) {
        if (engine != null && !engine.isBlank()) {
            runtimeEngine = engine;
        }
        if (build > 0) {
            runtimeBuild = build;
        }
        if (gameVersion > 0) {
            runtimeGameVersion = gameVersion;
        }
        if (lastTick != null && lastTick.isKnown()) {
            runtimeLastTick = lastTick;
        }
        if (runtimeUpdated || !Double.isFinite(millisPerTick) || millisPerTick <= 0.0) {
            return;
        }
        runtimeUpdated = true;
        clock = TickClock.create(millisPerTick,
                headerMetadata.playbackTicks().orElse(null),
                headerMetadata.playbackTimeSeconds().isPresent()
                        ? headerMetadata.playbackTimeSeconds().getAsDouble() : null);
        diagnostics.fact("clock.source", "clarity.runtime");
        diagnostics.fact("clock.millis_per_tick", millisPerTick);
        diagnostics.fact("clock.header_validated", clock.isHeaderValidated());
        if (!clock.isHeaderValidated()) {
            diagnostics.warn(clock.calibrationNote());
        }
    }

    public ReplayContext runtimeContext() {
        return new ReplayContext(
                runtimeEngine == null ? Optional.empty() : Optional.of(runtimeEngine),
                runtimeBuild == null ? Optional.empty() : Optional.of(runtimeBuild),
                runtimeGameVersion == null ? Optional.empty() : Optional.of(runtimeGameVersion),
                runtimeUpdated && clock.isCalibrated() ? OptionalDouble.of(clock.millisPerTick())
                        : OptionalDouble.empty(),
                runtimeLastTick == null ? Optional.empty() : Optional.of(runtimeLastTick));
    }

    public void finish() {
        diagnostics.fact("match_id", matchId);
        diagnostics.fact("event_count", sink.count());
        diagnostics.fact("players.mapped", players.mappedCount());
        diagnostics.fact("position_sampling_seconds", positionSamplingSeconds);
        diagnostics.fact("clock.calibrated", clock.isCalibrated());
        diagnostics.fact("clock.header_validated", clock.isHeaderValidated());
        diagnostics.fact("metadata.status", headerMetadata.metadataStatus());
        if (sink.count() == 0) {
            diagnostics.error("no events were extracted; refusing to mark the run successful");
        }
        if (players.mappedCount() != 10) {
            diagnostics.warn("mapped player count is " + players.mappedCount() + " (expected 10)");
        }
    }
}
