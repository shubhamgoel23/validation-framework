package io.github.shubhamgoel23.fluentvalidation.actuator;

import io.github.shubhamgoel23.fluentvalidation.Validator;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FluentValidationEndpointTest {
    static final class Request {
        String getState() { return null; }
        String getPostalCode() { return null; }
    }

    @Test void listsRulesWithoutPayloadData() {
        Validator<Request> validator = Validator.forType(Request.class)
            .whenCase("state", Request::getState, cases -> cases.on("OH", ohio -> ohio
                .ruleFor("postalCode", Request::getPostalCode, rules -> rules.matches("\\d{5}", "Use 5 digits"))))
            .build();
        ValidatorCatalog catalog = new ValidatorCatalog().register("request", validator);
        Map<String, Object> response = new FluentValidationEndpoint(catalog).validators();
        Map<?, ?> definition = (Map<?, ?>) response.get("request");
        assertEquals(Request.class.getName(), definition.get("targetType"));
        assertEquals(1, ((java.util.List<?>) definition.get("rules")).size());
        Map<?, ?> rule = (Map<?, ?>) ((java.util.List<?>) definition.get("rules")).get(0);
        assertEquals("postalCode", rule.get("path"));
        assertEquals("state = OH", rule.get("condition"));
        assertEquals("\\d{5}", ((Map<?, ?>) rule.get("parameters")).get("regex"));
    }
}
