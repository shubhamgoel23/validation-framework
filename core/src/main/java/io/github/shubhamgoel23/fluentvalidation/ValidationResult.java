package io.github.shubhamgoel23.fluentvalidation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Immutable outcome returned by {@link Validator#validate(Object)}. */
public final class ValidationResult {
    private final List<Violation> violations;

    ValidationResult(List<Violation> violations) {
        this.violations = Collections.unmodifiableList(new ArrayList<>(violations));
    }

    public boolean isValid() { return violations.isEmpty(); }
    public List<Violation> getViolations() { return violations; }

    /** Convert failures into the shared, framework-neutral Problem Details shape. */
    public ValidationProblem toProblem() { return ValidationProblem.from(this); }

    /** Return this result when valid, otherwise throw with the shared problem document. */
    public ValidationResult orThrow() {
        if (!isValid()) throw new ValidationException(toProblem());
        return this;
    }
}
