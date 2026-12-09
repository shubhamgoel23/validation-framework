package io.github.shubhamgoel23.fluentvalidation.actuator;

import io.github.shubhamgoel23.fluentvalidation.Validator;
import io.github.shubhamgoel23.fluentvalidation.actuator.autoconfigure.FluentValidationActuatorAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import static org.junit.jupiter.api.Assertions.*;

class FluentValidationActuatorAutoConfigurationTest {
    static final class Order {
        String getId() { return ""; }
    }

    @Test void discoversValidatorBeansAndExposesEndpointWithoutManualCatalogBean() {
        Validator<Order> orderValidator = Validator.forType(Order.class)
            .ruleFor("id", Order::getId, rules -> rules.notBlank())
            .build();

        new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(FluentValidationActuatorAutoConfiguration.class))
            .withBean("orderValidator", Validator.class, () -> orderValidator)
            .run(context -> {
                assertTrue(context.containsBean("fluentValidationValidatorCatalog"));
                assertTrue(context.containsBean("fluentValidationEndpoint"));
                assertTrue(context.containsBean("fluentValidationUiEndpoint"));
                assertNotNull(context.getBean(ValidatorCatalog.class));
                assertTrue(context.getBean(FluentValidationEndpoint.class).validators().containsKey("orderValidator"));
            });
    }

    @Test void exposesEmptyInventoryWhenNoValidatorsAreRegistered() {
        new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(FluentValidationActuatorAutoConfiguration.class))
            .run(context -> {
                assertTrue(context.containsBean("fluentValidationValidatorCatalog"));
                assertTrue(context.containsBean("fluentValidationEndpoint"));
                assertTrue(context.containsBean("fluentValidationUiEndpoint"));
                assertTrue(context.getBean(FluentValidationEndpoint.class).validators().isEmpty());
            });
    }
}
