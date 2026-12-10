package dev.dotaanal.core.replay.extraction;

import dev.dotaanal.event.validation.ValidationReport;
import dev.dotaanal.model.match.ReplayMetadata;

import java.nio.file.Path;

/** Outcome of one DEM → JSONL extraction run. */
public record ReplayExtractionResult(
        ReplayMetadata metadata,
        Path eventsPath,
        Path diagnosticsPath,
        Path matchInfoPath,
        int eventCount,
        String sha256,
        ParserDiagnostics.RunStatus status,
        ValidationReport validation) {

    public boolean successful() {
        return status == ParserDiagnostics.RunStatus.SUCCESS && validation.isValid();
    }
}
