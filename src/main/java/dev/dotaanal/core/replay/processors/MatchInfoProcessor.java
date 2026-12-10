package dev.dotaanal.core.replay.processors;

import dev.dotaanal.core.replay.extraction.ExtractionContext;
import dev.dotaanal.core.replay.extraction.ExtractionProcessor;
import dev.dotaanal.model.time.Tick;
import skadistats.clarity.event.Insert;
import skadistats.clarity.processor.reader.OnTickEnd;
import skadistats.clarity.processor.runner.Context;

/** Captures runtime engine/build/tick facts during the single replay pass. */
public final class MatchInfoProcessor implements ExtractionProcessor {

    @Insert
    private Context clarity;

    private final ExtractionContext extraction;

    public MatchInfoProcessor(ExtractionContext extraction) {
        this.extraction = extraction;
    }

    @OnTickEnd
    public void onTickEnd(boolean synthetic) {
        if (synthetic || clarity == null) {
            return;
        }
        extraction.updateRuntime(
                clarity.getEngineType() == null ? null : clarity.getEngineType().toString(),
                clarity.getBuildNumber(),
                clarity.getGameVersion(),
                clarity.getMillisPerTick(),
                clarity.getTick() > 0 ? Tick.of(clarity.getTick()) : null);
    }

    @Override
    public void finish(ExtractionContext context) {
        context.diagnostics().complete("MatchInfoProcessor");
    }
}
