package dev.dotaanal.core.replay.extraction;

/** Lifecycle hook for processors that need to flush state after a replay pass. */
public interface ExtractionProcessor {

    void finish(ExtractionContext context);
}
