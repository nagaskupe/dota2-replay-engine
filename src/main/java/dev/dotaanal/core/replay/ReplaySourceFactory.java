package dev.dotaanal.core.replay;

import skadistats.clarity.source.MappedFileSource;
import skadistats.clarity.source.Source;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * The only production factory for Clarity replay sources (ADR-003 §2).
 */
public final class ReplaySourceFactory {

    public Source open(Path replay) throws ReplayReadException {
        validateReplay(replay);
        try {
            return new MappedFileSource(replay.toAbsolutePath().normalize().toString());
        } catch (IOException | RuntimeException e) {
            throw new ReplayReadException("cannot open replay: " + e.getMessage(), e);
        }
    }

    public static void validateReplay(Path replay) throws ReplayReadException {
        if (replay == null) {
            throw new ReplayReadException("replay path is required");
        }
        if (!Files.isRegularFile(replay)) {
            throw new ReplayReadException("replay not found or not a regular file: " + replay);
        }
        String name = replay.getFileName().toString().toLowerCase(Locale.ROOT);
        if (name.endsWith(".bz2") || name.endsWith(".zst")) {
            throw new ReplayReadException("compressed replay is not supported yet: " + replay);
        }
    }
}
