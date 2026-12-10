package dev.dotaanal.core.replay;

import dev.dotaanal.model.match.MatchResult;
import dev.dotaanal.model.match.ReplayContext;
import dev.dotaanal.model.match.ReplayMetadata;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import skadistats.clarity.Clarity;
import skadistats.clarity.wire.dota.s2.proto.DOTAS2MatchMetadata.CDOTAMatchMetadataFile;
import skadistats.clarity.wire.shared.demo.proto.Demo.CDemoFileHeader;
import skadistats.clarity.wire.shared.demo.proto.Demo.CDemoFileInfo;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * Extraction-layer adapter around Clarity's header-level API.
 *
 * <p>This is the <em>only</em> production class that calls
 * {@code Clarity.infoForFile/headerForFile/metadataForFile}. It returns domain
 * types; no Clarity object escapes. A missing sidecar file is logged and
 * represented as {@code UNKNOWN}, never as "no match metadata".
 */
public final class ReplayMetadataReader {

    private static final Logger log = LoggerFactory.getLogger(ReplayMetadataReader.class);

    /** Reads header info only — no full replay pass. */
    public ReplayMetadata read(Path replay) throws ReplayReadException {
        return read(replay, ReplayContext.UNKNOWN);
    }

    /** Reads header info and merges the context captured by a replay pass. */
    public ReplayMetadata read(Path replay, ReplayContext context) throws ReplayReadException {
        ReplaySourceFactory.validateReplay(replay);

        String path = replay.toAbsolutePath().normalize().toString();
        CDemoFileInfo info;
        CDemoFileHeader header;
        try {
            info = Clarity.infoForFile(path);
            header = Clarity.headerForFile(path);
        } catch (IOException | RuntimeException e) {
            throw new ReplayReadException("failed to read replay header: " + e.getMessage(), e);
        }

        Optional<String> matchId = readMatchId(info);
        Optional<String> mapName = optionalText(header.getMapName());
        Optional<Integer> buildNumber = header.getBuildNum() > 0
                ? Optional.of(header.getBuildNum()) : Optional.empty();

        int playbackTicks = info.getPlaybackTicks();
        float playbackTime = info.getPlaybackTime();

        return new ReplayMetadata(
                replay.getFileName().toString(),
                matchId,
                mapName,
                buildNumber,
                Optional.empty(),
                Optional.empty(),
                playbackTicks > 0 ? Optional.of(playbackTicks) : Optional.empty(),
                finiteFloat(playbackTime),
                OptionalDouble.empty(),
                Optional.empty(),
                readMetadataStatus(path)
        ).withContext(context == null ? ReplayContext.UNKNOWN : context);
    }

    /**
     * Reads the result and roster from the DEM header only.
     *
     * <p>This is the P3-01 confirmed source for {@code game_winner} and
     * {@code player_info} (steam id, team, hero). Failures stay UNKNOWN.
     */
    public MatchResult readResult(Path replay) {
        try {
            ReplaySourceFactory.validateReplay(replay);
            String path = replay.toAbsolutePath().normalize().toString();
            CDemoFileInfo info = Clarity.infoForFile(path);
            var dota = info.getGameInfo().getDota();
            OptionalInt winner = dota.getGameWinner() > 0
                    ? OptionalInt.of(dota.getGameWinner()) : OptionalInt.empty();
            List<MatchResult.PlayerInfo> players = dota.getPlayerInfoList().stream()
                    .filter(player -> player.getSteamid() > 0L)
                    .map(player -> new MatchResult.PlayerInfo(
                            player.getSteamid(),
                            player.getGameTeam(),
                            optionalText(player.getHeroName()).orElse("UNKNOWN"),
                            optionalText(player.getPlayerName()).orElse("UNKNOWN")))
                    .toList();
            return new MatchResult(winner, players);
        } catch (IOException | RuntimeException | ReplayReadException e) {
            log.debug("match result unavailable for {}: {}", replay, e.toString());
            return MatchResult.unknown();
        }
    }

    /** Builds the ADR-004 clock from the values present in the metadata. */
    public TickClock tickClockFor(ReplayMetadata metadata) {
        return TickClock.create(
                metadata.millisPerTick().orElse(Double.NaN),
                metadata.playbackTicks().orElse(null),
                metadata.playbackTimeSeconds().isPresent()
                        ? metadata.playbackTimeSeconds().getAsDouble() : null);
    }

    private static Optional<String> readMatchId(CDemoFileInfo info) {
        long id = info.getGameInfo().getDota().getMatchId();
        return id > 0 ? Optional.of(Long.toString(id)) : Optional.empty();
    }

    private static ReplayMetadata.MetadataStatus readMetadataStatus(String path) {
        try {
            CDOTAMatchMetadataFile metadata = Clarity.metadataForFile(path);
            return metadata != null
                    ? ReplayMetadata.MetadataStatus.AVAILABLE
                    : ReplayMetadata.MetadataStatus.UNKNOWN;
        } catch (IOException | RuntimeException e) {
            // Phase 0 observed InvocationTargetException on all four fixtures.
            // This is "not confirmed", not "absent" — keep the status UNKNOWN.
            log.debug("match metadata sidecar unavailable for {}: {}", path, e.toString());
            return ReplayMetadata.MetadataStatus.UNKNOWN;
        }
    }

    private static Optional<String> optionalText(String value) {
        return value != null && !value.isBlank() ? Optional.of(value) : Optional.empty();
    }

    private static OptionalDouble finiteFloat(float value) {
        return Float.isFinite(value) && value > 0.0
                ? OptionalDouble.of(value) : OptionalDouble.empty();
    }

    /** Diagnostic helper for {@code doctor}; does not parse the replay. */
    public String describeReplay(Path replay) {
        if (!Files.isRegularFile(replay)) {
            return "UNKNOWN: not a regular file";
        }
        return replay.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".dem")
                ? "OK: .dem file present"
                : "UNKNOWN: unsupported replay extension";
    }
}
