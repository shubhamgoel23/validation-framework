package io.github.shubhamgoel23.fluentvalidation.actuator;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.springframework.boot.actuate.endpoint.annotation.ReadOperation;
import org.springframework.boot.actuate.endpoint.web.annotation.WebEndpoint;

/** Read-only browser view of the registered validation rules. */
@WebEndpoint(id = "fluentvalidation-ui")
public final class FluentValidationUiEndpoint {
    private static final String PAGE = "/META-INF/fluent-validation-ui.html";

    @ReadOperation(produces = "text/html")
    public String index() {
        try (InputStream page = FluentValidationUiEndpoint.class.getResourceAsStream(PAGE)) {
            if (page == null) {
                throw new IllegalStateException("Missing bundled Fluent Validation UI: " + PAGE);
            }
            return new String(page.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to load the Fluent Validation UI", exception);
        }
    }
}
