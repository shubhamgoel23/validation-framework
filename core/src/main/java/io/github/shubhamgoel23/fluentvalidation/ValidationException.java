package io.github.shubhamgoel23.fluentvalidation;

import java.util.Objects;

/** Thrown by {@link ValidationResult#orThrow()} and carries the shared problem document. */
public final class ValidationException extends RuntimeException {
    private final ValidationProblem problem;

    public ValidationException(ValidationProblem problem) {
        super(Objects.requireNonNull(problem, "problem").getDetail());
        this.problem = problem;
    }

    public ValidationProblem getProblem() { return problem; }
}
