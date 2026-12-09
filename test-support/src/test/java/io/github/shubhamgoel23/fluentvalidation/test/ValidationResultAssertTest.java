package io.github.shubhamgoel23.fluentvalidation.test;

import io.github.shubhamgoel23.fluentvalidation.ValidationResult;
import io.github.shubhamgoel23.fluentvalidation.Validator;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ValidationResultAssertTest {
    static final class Payload {
        String getName() { return ""; }
    }

    @Test void assertsValidityAndNamedFieldFailuresWithoutManualIteration() {
        Validator<Payload> validator = Validator.forType(Payload.class)
            .ruleFor("name", Payload::getName, rules -> rules.notBlank("Name is required"))
            .build();
        ValidationResult invalid = validator.validate(new Payload());

        ValidationResultAssert.assertThat(invalid)
            .isInvalid()
            .hasViolation("name", "NotBlank", "Name is required")
            .hasViolationCount(1);

        assertThrows(AssertionError.class, () -> ValidationResultAssert.assertThat(invalid).isValid());
    }
}
