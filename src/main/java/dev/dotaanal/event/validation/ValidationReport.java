package dev.dotaanal.event.validation;

import java.util.List;

/** Result of a schema validation pass. */
public record ValidationReport(List<String> errors, List<String> warnings) {

    public ValidationReport {
        errors = List.copyOf(errors);
        warnings = List.copyOf(warnings);
    }

    public static ValidationReport ok() {
        return new ValidationReport(List.of(), List.of());
    }

    public boolean isValid() {
        return errors.isEmpty();
    }
}
