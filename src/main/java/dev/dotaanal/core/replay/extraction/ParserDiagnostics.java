package dev.dotaanal.core.replay.extraction;

import dev.dotaanal.core.replay.ReplayReadException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Deterministic, human-readable diagnostics for one replay pass (blueprint §20.2).
 *
 * <p>An error automatically flips the run to {@code INCOMPLETE}. Diagnostics
 * never turn an unconfirmed capability into {@code FALSE}: missing values are
 * recorded as {@code UNKNOWN} facts.
 */
public final class ParserDiagnostics {

    public enum RunStatus {
        SUCCESS, INCOMPLETE
    }

    private final List<String> errors = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    private final Map<String, String> facts = new TreeMap<>();
    private final Map<String, Long> counters = new TreeMap<>();
    private final TreeSet<String> completedProcessors = new TreeSet<>();

    private RunStatus status = RunStatus.SUCCESS;
    private String failureMessage = null;

    public void error(String message) {
        errors.add(Objects.requireNonNull(message, "message"));
        status = RunStatus.INCOMPLETE;
    }

    public void warn(String message) {
        warnings.add(Objects.requireNonNull(message, "message"));
    }

    public void fail(String message) {
        error(message);
        if (failureMessage == null) {
            failureMessage = message;
        }
    }

    public void increment(String counter) {
        counters.merge(Objects.requireNonNull(counter, "counter"), 1L, Long::sum);
    }

    public void add(String counter, long amount) {
        counters.merge(Objects.requireNonNull(counter, "counter"), amount, Long::sum);
    }

    public void fact(String key, Object value) {
        facts.put(Objects.requireNonNull(key, "key"), value == null ? "UNKNOWN" : String.valueOf(value));
    }

    public void complete(String processor) {
        completedProcessors.add(Objects.requireNonNull(processor, "processor"));
    }

    public RunStatus status() {
        return status;
    }

    public boolean complete() {
        return status == RunStatus.SUCCESS;
    }

    public String failureMessage() {
        return failureMessage;
    }

    public List<String> errors() {
        return List.copyOf(errors);
    }

    public List<String> warnings() {
        return List.copyOf(warnings);
    }

    public Map<String, String> facts() {
        return new LinkedHashMap<>(facts);
    }

    public Map<String, Long> counters() {
        return new LinkedHashMap<>(counters);
    }

    public void write(Path path) throws ReplayReadException {
        if (path == null) {
            throw new IllegalArgumentException("path is null");
        }
        StringBuilder out = new StringBuilder("=== Parser diagnostics ===\n")
                .append("status: ").append(status).append('\n');
        if (failureMessage != null) {
            out.append("failure: ").append(failureMessage).append('\n');
        }
        out.append("\n--- facts ---\n");
        facts.forEach((key, value) -> out.append(key).append(": ").append(value).append('\n'));
        out.append("\n--- counters ---\n");
        counters.forEach((key, value) -> out.append(key).append(": ").append(value).append('\n'));
        out.append("\n--- completed processors ---\n");
        completedProcessors.forEach(processor -> out.append(processor).append('\n'));
        if (completedProcessors.isEmpty()) {
            out.append("UNKNOWN\n");
        }
        out.append("\n--- errors ---\n");
        if (errors.isEmpty()) {
            out.append("none\n");
        } else {
            errors.forEach(message -> out.append(message).append('\n'));
        }
        out.append("\n--- warnings ---\n");
        if (warnings.isEmpty()) {
            out.append("none\n");
        } else {
            warnings.forEach(message -> out.append(message).append('\n'));
        }
        try {
            Path parent = path.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(path, out.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new dev.dotaanal.core.replay.ReplayReadException(
                    "cannot write parser diagnostics: " + path + " (" + e.getMessage() + ")", e);
        }
    }
}
