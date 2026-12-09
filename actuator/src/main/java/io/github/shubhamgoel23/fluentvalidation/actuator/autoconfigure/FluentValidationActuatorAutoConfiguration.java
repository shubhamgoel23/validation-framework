package io.github.shubhamgoel23.fluentvalidation.actuator.autoconfigure;

import io.github.shubhamgoel23.fluentvalidation.Validator;
import io.github.shubhamgoel23.fluentvalidation.actuator.FluentValidationEndpoint;
import io.github.shubhamgoel23.fluentvalidation.actuator.FluentValidationUiEndpoint;
import io.github.shubhamgoel23.fluentvalidation.actuator.ValidatorCatalog;
import java.util.Map;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Registers the rule inventory endpoint when Actuator and fluent validators are present. */
@AutoConfiguration
public class FluentValidationActuatorAutoConfiguration {
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.springframework.boot.actuate.endpoint.annotation.Endpoint")
    static class ActuatorConfiguration {
        @Bean
        @ConditionalOnBean(Validator.class)
        @ConditionalOnMissingBean(ValidatorCatalog.class)
        ValidatorCatalog fluentValidationValidatorCatalog(ListableBeanFactory beanFactory) {
            ValidatorCatalog catalog = new ValidatorCatalog();
            for (Map.Entry<String, Validator> entry : beanFactory.getBeansOfType(Validator.class).entrySet()) {
                catalog.register(entry.getKey(), entry.getValue());
            }
            return catalog;
        }

        @Bean
        @ConditionalOnBean(ValidatorCatalog.class)
        @ConditionalOnMissingBean(FluentValidationEndpoint.class)
        FluentValidationEndpoint fluentValidationEndpoint(ValidatorCatalog catalog) {
            return new FluentValidationEndpoint(catalog);
        }

        @Bean
        @ConditionalOnBean(ValidatorCatalog.class)
        @ConditionalOnMissingBean(FluentValidationUiEndpoint.class)
        FluentValidationUiEndpoint fluentValidationUiEndpoint() {
            return new FluentValidationUiEndpoint();
        }
    }
}
