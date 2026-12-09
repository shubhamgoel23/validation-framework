package io.github.shubhamgoel23.fluentvalidation.test;

import io.github.shubhamgoel23.fluentvalidation.ValidationResult;
import io.github.shubhamgoel23.fluentvalidation.Violation;
import java.util.List;
import org.assertj.core.api.AbstractAssert;

/** AssertJ assertions for validation results in application tests. */
public final class ValidationResultAssert extends AbstractAssert<ValidationResultAssert, ValidationResult> {
    private ValidationResultAssert(ValidationResult actual) {
        super(actual, ValidationResultAssert.class);
    }

    public static ValidationResultAssert assertThat(ValidationResult actual) {
        return new ValidationResultAssert(actual);
    }

    public ValidationResultAssert isValid() {
        isNotNull();
        if (!actual.isValid()) failWithMessage("Expected validation to pass, but found violations: %s", actual.getViolations());
        return this;
    }

    public ValidationResultAssert isInvalid() {
        isNotNull();
        if (actual.isValid()) failWithMessage("Expected validation to fail, but it was valid");
        return this;
    }

    public ValidationResultAssert hasViolation(String path, String code) {
        isNotNull();
        for (Violation violation : actual.getViolations()) {
            if (violation.getPropertyPath().equals(path) && violation.getCode().equals(code)) return this;
        }
        failWithMessage("Expected a violation at <%s> with code <%s>, but found: %s", path, code, actual.getViolations());
        return this;
    }

    public ValidationResultAssert hasViolation(String path, String code, String message) {
        hasViolation(path, code);
        for (Violation violation : actual.getViolations()) {
            if (violation.getPropertyPath().equals(path) && violation.getCode().equals(code)
                    && violation.getMessage().equals(message)) return this;
        }
        failWithMessage("Expected violation at <%s> with code <%s> and message <%s>, but found: %s",
            path, code, message, actual.getViolations());
        return this;
    }

    public ValidationResultAssert hasNoViolationAt(String path) {
        isNotNull();
        List<Violation> violations = actual.getViolations();
        for (Violation violation : violations) {
            if (violation.getPropertyPath().equals(path)) {
                failWithMessage("Expected no violation at <%s>, but found: %s", path, violation);
            }
        }
        return this;
    }

    public ValidationResultAssert hasViolationCount(int count) {
        isNotNull();
        if (actual.getViolations().size() != count) {
            failWithMessage("Expected <%s> violations, but found <%s>: %s", count,
                actual.getViolations().size(), actual.getViolations());
        }
        return this;
    }
}
