package io.github.shubhamgoel23.fluentvalidation.autoconfigure;

import io.github.shubhamgoel23.fluentvalidation.Validator;
import io.github.shubhamgoel23.fluentvalidation.spring.CompositeFluentValidator;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import static org.junit.jupiter.api.Assertions.*;

class FluentValidationAutoConfigurationTest {
    static final class Payload {
        String getName() { return ""; }
    }

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(FluentValidationAutoConfiguration.class, FluentValidationWebMvcAutoConfiguration.class));

    @Test void createsCompositeWhenUserDefinesValidators() {
        Validator<Payload> validator = Validator.forType(Payload.class)
            .ruleFor("name", Payload::getName, rules -> rules.notBlank())
            .build();

        contextRunner.withBean("payloadValidator", Validator.class, () -> validator)
            .run(context -> {
                assertTrue(context.containsBean("fluentValidationCompositeValidator"));
                CompositeFluentValidator composite = context.getBean(CompositeFluentValidator.class);
                assertTrue(composite.supports(Payload.class));
                assertFalse(composite.supports(String.class));
            });
    }

    @Test void registersMvcConfigurerWhenMvcIsOnTheClasspath() {
        Validator<Payload> validator = Validator.forType(Payload.class).build();
        contextRunner.withBean("payloadValidator", Validator.class, () -> validator)
            .run(context -> {
                assertTrue(context.getBeansOfType(WebMvcConfigurer.class).size() >= 1);
            });
    }

    @Test void backsOffWhenApplicationProvidesItsOwnComposite() {
        CompositeFluentValidator custom = new CompositeFluentValidator(Collections.emptyList());
        contextRunner.withBean("customComposite", CompositeFluentValidator.class, () -> custom)
            .run(context -> assertSame(custom, context.getBean(CompositeFluentValidator.class)));
    }

    @Test void registersGlobalValidatorForServletApplications() {
        Validator<Payload> validator = Validator.forType(Payload.class).build();
        new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(FluentValidationAutoConfiguration.class, FluentValidationWebMvcAutoConfiguration.class))
            .withBean("payloadValidator", Validator.class, () -> validator)
            .run(context -> {
                assertTrue(context.containsBean("fluentValidationWebMvcConfigurer"));
                assertTrue(context.getBeansOfType(WebMvcConfigurer.class).size() >= 1);
            });
    }
}
