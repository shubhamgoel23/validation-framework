package io.github.shubhamgoel23.fluentvalidation.actuator;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FluentValidationUiEndpointTest {
    @Test void servesBundledReadOnlyRuleExplorer() {
        String page = new FluentValidationUiEndpoint().index();

        assertTrue(page.contains("Rules, in plain sight."));
        assertTrue(page.contains("/fluentvalidation-ui"));
        assertTrue(page.contains("Applies when"));
        assertTrue(page.contains("textContent"));
    }
}
