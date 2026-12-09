package io.github.shubhamgoel23.fluentvalidation.spring;

import io.github.shubhamgoel23.fluentvalidation.ValidationResult;
import io.github.shubhamgoel23.fluentvalidation.Validator;
import io.github.shubhamgoel23.fluentvalidation.Violation;
import java.util.Objects;
import org.springframework.validation.Errors;

/** Adapts a fluent validator to Spring MVC and Spring's {@code Errors} API. */
public final class FluentValidatorAdapter<T> implements org.springframework.validation.Validator {
    private final Validator<T> delegate;

    public FluentValidatorAdapter(Validator<T> delegate) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
    }

    @Override public boolean supports(Class<?> type) {
        return type != null && delegate.getTargetType().isAssignableFrom(type);
    }

    @Override public void validate(Object target, Errors errors) {
        Objects.requireNonNull(errors, "errors");
        if (target != null && !supports(target.getClass())) {
            throw new IllegalArgumentException("Validator does not support " + target.getClass().getName());
        }
        ValidationResult result = delegate.validate(target == null ? null : delegate.getTargetType().cast(target));
        for (Violation violation : result.getViolations()) {
            if (violation.getPropertyPath().isEmpty()) {
                errors.reject(violation.getCode(), violation.getMessage());
            } else {
                errors.rejectValue(violation.getPropertyPath(), violation.getCode(), violation.getMessage());
            }
        }
    }
}
