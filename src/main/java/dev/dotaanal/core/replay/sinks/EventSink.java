package dev.dotaanal.core.replay.sinks;

import dev.dotaanal.core.replay.ReplayReadException;
import dev.dotaanal.model.event.GameEvent;

import java.nio.file.Path;

/**
 * Streaming destination for normalized events.
 *
 * <p>Implementations write to a pending artifact first. A complete run commits
 * it as the canonical file; an incomplete run leaves the pending file intact
 * and never replaces a previous successful result (blueprint §20.2).
 */
public interface EventSink {

    void accept(GameEvent event);

    Path pendingPath();

    int count();

    String sha256();

    /** Closes the pending writer so the artifact can be validated. */
    void flush();

    void commit(boolean complete) throws ReplayReadException;

    void abort();
}
