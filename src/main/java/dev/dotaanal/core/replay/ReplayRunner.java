package dev.dotaanal.core.replay;

import dev.dotaanal.core.replay.extraction.ExtractionContext;
import dev.dotaanal.core.replay.extraction.ExtractionProcessor;
import dev.dotaanal.core.replay.extraction.MatchInfoWriter;
import dev.dotaanal.core.replay.extraction.ParserDiagnostics;
import dev.dotaanal.core.replay.extraction.ReplayExtractionResult;
import dev.dotaanal.core.replay.extraction.TimelineWriter;
import dev.dotaanal.core.replay.processors.CombatLogProcessor;
import dev.dotaanal.core.replay.processors.ItemStateProcessor;
import dev.dotaanal.core.replay.processors.MatchInfoProcessor;
import dev.dotaanal.core.replay.processors.PlayerRegistryProcessor;
import dev.dotaanal.core.replay.processors.PlayerStatsProcessor;
import dev.dotaanal.core.replay.processors.PositionSamplerProcessor;
import dev.dotaanal.core.replay.processors.TimelineProcessor;
import dev.dotaanal.core.replay.sinks.EventSink;
import dev.dotaanal.core.replay.stats.PlayerStatsWriter;
import dev.dotaanal.model.match.MatchResult;
import dev.dotaanal.core.replay.sinks.JsonlEventSink;
import dev.dotaanal.event.validation.EventSchemaValidator;
import dev.dotaanal.event.validation.ValidationReport;
import dev.dotaanal.model.match.ReplayContext;
import dev.dotaanal.model.match.ReplayMetadata;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import skadistats.clarity.processor.runner.SimpleRunner;
import skadistats.clarity.source.Source;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * One pass over a replay. The same pass can feed many processors
 * ("parse once — analyze many", ADR-003 §3).
 */
public final class ReplayRunner {

    private static final Logger log = LoggerFactory.getLogger(ReplayRunner.class);

    private final ReplaySourceFactory sourceFactory;
    private final ReplayMetadataReader metadataReader;
    private final EventSchemaValidator validator = new EventSchemaValidator();
    private final MatchInfoWriter matchInfoWriter = new MatchInfoWriter();
    private final PlayerStatsWriter playerStatsWriter = new PlayerStatsWriter();
    private final TimelineWriter timelineWriter = new TimelineWriter();

    public ReplayRunner() {
        this(new ReplaySourceFactory(), new ReplayMetadataReader());
    }

    public ReplayRunner(ReplaySourceFactory sourceFactory) {
        this(sourceFactory, new ReplayMetadataReader());
    }

    public ReplayRunner(ReplaySourceFactory sourceFactory, ReplayMetadataReader metadataReader) {
        this.sourceFactory = Objects.requireNonNull(sourceFactory, "sourceFactory");
        this.metadataReader = Objects.requireNonNull(metadataReader, "metadataReader");
    }

    /** Runs one replay pass with the supplied Clarity processors. */
    public void run(Path replay, Object... processors) throws ReplayReadException {
        Objects.requireNonNull(replay, "replay");
        try (Source source = sourceFactory.open(replay)) {
            new SimpleRunner(source).runWith(processors);
        } catch (IOException e) {
            throw new ReplayReadException("failed to parse replay: " + e.getMessage(), e);
        } catch (RuntimeException e) {
            // Keep parser failures diagnosable; do not silently produce empty data.
            throw new ReplayReadException("replay pass failed (" + e.getClass().getSimpleName() + "): "
                    + e.getMessage(), e);
        }
    }

    /** Convenience pass that collects only runtime context (build, tick interval, last tick). */
    public ReplayContext probe(Path replay) throws ReplayReadException {
        ReplayContextProbe probe = new ReplayContextProbe();
        run(replay, probe);
        return probe.result();
    }

    /**
     * Extracts normalized events, match metadata and diagnostics from one DEM.
     * Failures are returned as an INCOMPLETE result; partial data is preserved
     * under {@code .partial} names and never replaces a successful artifact.
     */
    public ReplayExtractionResult extract(Path replay, Path eventsPath, Path matchInfoPath,
                                          Path diagnosticsPath, double positionSamplingSeconds)
            throws ReplayReadException {
        return extract(replay, eventsPath, matchInfoPath, diagnosticsPath, null,
                positionSamplingSeconds);
    }

    /** Same pass, optionally writing the P3 player stats artifact (ADR-032). */
    public ReplayExtractionResult extract(Path replay, Path eventsPath, Path matchInfoPath,
                                          Path diagnosticsPath, Path playerStatsPath,
                                          double positionSamplingSeconds)
            throws ReplayReadException {
        Path canonicalEvents = eventsPath.toAbsolutePath().normalize();
        Path matchInfo = matchInfoPath.toAbsolutePath().normalize();
        Path diagnosticsFile = diagnosticsPath.toAbsolutePath().normalize();
        ParserDiagnostics diagnostics = new ParserDiagnostics();
        createParentDirectories(canonicalEvents, matchInfo, diagnosticsFile);

        ReplayMetadata header;
        try {
            ReplaySourceFactory.validateReplay(replay);
            header = metadataReader.read(replay);
        } catch (ReplayReadException e) {
            ReplayMetadata unknown = unknownMetadata(replay);
            diagnostics.fact("source_replay_id", unknown.sourceReplayId());
            diagnostics.fail("cannot read replay header: " + e.getMessage());
            log.error("cannot read replay header for {}: {}", replay, e.getMessage());
            writeDiagnostics(diagnosticsFile, diagnostics);
            return new ReplayExtractionResult(unknown, canonicalEvents, diagnosticsFile, matchInfo,
                    0, "", diagnostics.status(), new ValidationReport(
                            List.of("replay header is UNKNOWN"), List.of()));
        }
        diagnostics.fact("source_replay_id", header.sourceReplayId());
        diagnostics.fact("metadata.status", header.metadataStatus());
        diagnostics.fact("header.playback_ticks",
                header.playbackTicks().map(Object::toString).orElse("UNKNOWN"));
        diagnostics.fact("header.playback_time_seconds", header.playbackTimeSeconds().isPresent()
                ? header.playbackTimeSeconds().getAsDouble() : "UNKNOWN");

        Long resolvedMatchId = resolveMatchId(header, replay);
        if (resolvedMatchId == null) {
            diagnostics.fail("match id is UNKNOWN in header and replay filename; cannot create events");
            writeDiagnostics(diagnosticsFile, diagnostics);
            log.error("{}", diagnostics.failureMessage());
            return new ReplayExtractionResult(header, canonicalEvents, diagnosticsFile, matchInfo,
                    0, "", diagnostics.status(), new ValidationReport(
                            List.of("match id is UNKNOWN"), List.of()));
        }

        EventSink sink = new JsonlEventSink(canonicalEvents, resolvedMatchId);
        ExtractionContext extraction = new ExtractionContext(
                resolvedMatchId, header, sink, diagnostics, positionSamplingSeconds);
        MatchResult matchResult = metadataReader.readResult(replay);
        PlayerStatsProcessor playerStats = new PlayerStatsProcessor(extraction, matchResult);
        TimelineProcessor timeline = new TimelineProcessor();
        List<ExtractionProcessor> processors = List.of(
                new MatchInfoProcessor(extraction),
                new PlayerRegistryProcessor(extraction),
                new CombatLogProcessor(extraction),
                new PositionSamplerProcessor(extraction),
                new ItemStateProcessor(extraction),
                playerStats,
                timeline);

        try {
            run(replay, processors.toArray());
            processors.forEach(processor -> processor.finish(extraction));
        } catch (ReplayReadException e) {
            diagnostics.fail("replay pass failed: " + e.getMessage());
            log.error("replay pass failed for {}", replay, e);
        } finally {
            try {
                sink.flush();
            } catch (RuntimeException e) {
                diagnostics.fail("cannot flush event sink: " + e.getMessage());
                log.error("cannot flush event sink for {}", replay, e);
            }
        }

        extraction.finish();
        ValidationReport validation = validator.validateJsonl(sink.pendingPath());
        validation.errors().forEach(error -> diagnostics.error("event validation: " + error));
        validation.warnings().forEach(diagnostics::warn);
        diagnostics.fact("validation.errors", validation.errors().size());
        diagnostics.fact("validation.warnings", validation.warnings().size());

        boolean complete = diagnostics.complete();
        try {
            sink.commit(complete);
            Path writtenMatchInfo = matchInfoWriter.write(extraction, matchInfo, complete);
            if (playerStatsPath != null) {
                playerStatsWriter.write(playerStats.stats(), playerStatsPath, complete);
                if (complete) {
                    timelineWriter.write(timeline.timeline(), playerStats.stats(), resolvedMatchId,
                            playerStatsPath.resolveSibling(resolvedMatchId + ".timeline.json"));
                }
            }
            diagnostics.write(diagnosticsFile);
            Path writtenEvents = complete ? canonicalEvents : sink.pendingPath();
            return new ReplayExtractionResult(
                    header.withContext(extraction.runtimeContext()),
                    writtenEvents, diagnosticsFile, writtenMatchInfo, sink.count(), sink.sha256(),
                    diagnostics.status(), validation);
        } catch (ReplayReadException e) {
            sink.abort();
            diagnostics.fail("cannot commit artifacts: " + e.getMessage());
            writeDiagnostics(diagnosticsFile, diagnostics);
            log.error("cannot commit extraction artifacts for {}", replay, e);
            return new ReplayExtractionResult(
                    header.withContext(extraction.runtimeContext()),
                    sink.pendingPath(), diagnosticsFile, matchInfo, sink.count(), sink.sha256(),
                    diagnostics.status(), validation);
        }
    }

    private static ReplayMetadata unknownMetadata(Path replay) {
        String sourceId = replay == null ? "UNKNOWN" : replay.getFileName().toString();
        return new ReplayMetadata(sourceId, Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty(), Optional.empty(), OptionalDouble.empty(),
                OptionalDouble.empty(), Optional.empty(), ReplayMetadata.MetadataStatus.UNKNOWN);
    }

    private static void writeDiagnostics(Path path, ParserDiagnostics diagnostics) {
        try {
            diagnostics.write(path);
        } catch (ReplayReadException e) {
            log.error("cannot write parser diagnostics to {}", path, e);
        }
    }

    private static Long resolveMatchId(ReplayMetadata metadata, Path replay) {
        if (metadata.matchId().isPresent()) {
            try {
                long value = Long.parseLong(metadata.matchId().get());
                if (value > 0L) {
                    return value;
                }
            } catch (NumberFormatException ignored) {
                // Fall through to the filename.
            }
        }
        String name = replay.getFileName().toString();
        int dot = name.indexOf('.');
        String stem = dot > 0 ? name.substring(0, dot) : name;
        if (stem.chars().allMatch(Character::isDigit) && !stem.isEmpty()) {
            try {
                long value = Long.parseLong(stem);
                return value > 0L ? value : null;
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static void createParentDirectories(Path... paths) throws ReplayReadException {
        try {
            for (Path path : paths) {
                Path parent = path.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
            }
        } catch (IOException e) {
            throw new ReplayReadException("cannot create output directories: " + e.getMessage(), e);
        }
    }
}
