package io.github.shubhamgoel23.fluentvalidation;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Immutable, reusable validator for one payload type. */
public final class Validator<T> {
    private final Class<T> targetType;
    final List<ValidatorBuilder.RuleEntry<T>> rules;

    Validator(Class<T> targetType, List<ValidatorBuilder.RuleEntry<T>> rules) {
        this.targetType = targetType;
        this.rules = rules;
    }

    public static <T> ValidatorBuilder<T> forType(Class<T> targetType) {
        return new ValidatorBuilder<>(targetType);
    }

    public Class<T> getTargetType() { return targetType; }

    /** Returns the configured rules without running validation or inspecting a payload. */
    public List<RuleDescription> describe() {
        List<RuleDescription> descriptions = new ArrayList<>();
        for (ValidatorBuilder.RuleEntry<T> entry : rules) descriptions.addAll(entry.descriptions);
        return java.util.Collections.unmodifiableList(descriptions);
    }

    public ValidationResult validate(T payload) {
        List<Violation> violations = new ArrayList<>();
        if (payload == null) {
            violations.add(new Violation("", "NotNull", "Object must not be null"));
        } else {
            validateInto(payload, "", violations);
        }
        return new ValidationResult(violations);
    }

    void validateInto(T payload, String prefix, List<Violation> violations) {
        for (ValidatorBuilder.RuleEntry<T> entry : rules) entry.rule.validate(payload, prefix, violations);
    }
}
