package io.github.shubhamgoel23.fluentvalidation.spring;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import org.springframework.validation.Errors;

/** Routes Spring validation to each fluent validator that supports the payload type. */
public final class CompositeFluentValidator implements org.springframework.validation.Validator {
    private final List<FluentValidatorAdapter<?>> validators;

    public CompositeFluentValidator(List<FluentValidatorAdapter<?>> validators) {
        this.validators = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(validators, "validators")));
    }

    @Override public boolean supports(Class<?> type) {
        if (type == null) return false;
        for (FluentValidatorAdapter<?> validator : validators) {
            if (validator.supports(type)) return true;
        }
        return false;
    }

    @Override public void validate(Object target, Errors errors) {
        Objects.requireNonNull(errors, "errors");
        if (target == null) return;
        boolean matched = false;
        for (FluentValidatorAdapter<?> validator : validators) {
            if (validator.supports(target.getClass())) {
                matched = true;
                validator.validate(target, errors);
            }
        }
        if (!matched) throw new IllegalArgumentException("No fluent validator supports " + target.getClass().getName());
    }
}
