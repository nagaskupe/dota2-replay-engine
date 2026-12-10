package dev.dotaanal.model.match;

import dev.dotaanal.model.time.Tick;

import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * Header-level facts about a replay, plus (optionally) runtime context.
 *
 * <p>Every field that could not be confirmed is empty rather than false or
 * zero. In particular, missing sidecar metadata yields
 * {@link MetadataStatus#UNKNOWN}, never "no match metadata".
 */
public record ReplayMetadata(
        String sourceReplayId,
        Optional<String> matchId,
        Optional<String> mapName,
        Optional<Integer> buildNumber,
        Optional<String> engineType,
        Optional<Integer> gameVersion,
        Optional<Integer> playbackTicks,
        OptionalDouble playbackTimeSeconds,
        OptionalDouble millisPerTick,
        Optional<Tick> lastTick,
        MetadataStatus metadataStatus) {

    public enum MetadataStatus {
        AVAILABLE, UNKNOWN
    }

    public ReplayMetadata {
        Objects.requireNonNull(sourceReplayId, "sourceReplayId");
        Objects.requireNonNull(matchId, "matchId");
        Objects.requireNonNull(mapName, "mapName");
        Objects.requireNonNull(buildNumber, "buildNumber");
        Objects.requireNonNull(engineType, "engineType");
        Objects.requireNonNull(gameVersion, "gameVersion");
        Objects.requireNonNull(playbackTicks, "playbackTicks");
        Objects.requireNonNull(playbackTimeSeconds, "playbackTimeSeconds");
        Objects.requireNonNull(millisPerTick, "millisPerTick");
        Objects.requireNonNull(lastTick, "lastTick");
        Objects.requireNonNull(metadataStatus, "metadataStatus");
    }

    /** Returns a copy enriched with runtime context from a replay pass. */
    public ReplayMetadata withContext(ReplayContext context) {
        Objects.requireNonNull(context, "context");
        return new ReplayMetadata(
                sourceReplayId,
                matchId,
                mapName,
                buildNumber.or(() -> context.buildNumber()),
                engineType.or(() -> context.engineType()),
                gameVersion.or(() -> context.gameVersion()),
                playbackTicks,
                playbackTimeSeconds,
                context.millisPerTick().isPresent() ? context.millisPerTick() : millisPerTick,
                context.lastTick().isPresent() ? context.lastTick() : lastTick,
                metadataStatus);
    }

    public String displayMatchId() {
        return matchId.map(Object::toString).orElse("UNKNOWN");
    }
}
