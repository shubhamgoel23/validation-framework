package io.github.shubhamgoel23.fluentvalidation.autoconfigure;

import io.github.shubhamgoel23.fluentvalidation.spring.CompositeFluentValidator;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/** Registers the composite with Spring MVC when MVC is present. */
@AutoConfiguration(after = FluentValidationAutoConfiguration.class)
@ConditionalOnClass(name = "org.springframework.web.servlet.config.annotation.WebMvcConfigurer")
public class FluentValidationWebMvcAutoConfiguration {
    @Bean
    @ConditionalOnBean(CompositeFluentValidator.class)
    @ConditionalOnMissingBean(name = "fluentValidationWebMvcConfigurer")
    org.springframework.web.servlet.config.annotation.WebMvcConfigurer fluentValidationWebMvcConfigurer(
            CompositeFluentValidator validator) {
        return new org.springframework.web.servlet.config.annotation.WebMvcConfigurer() {
            @Override
            public org.springframework.validation.Validator getValidator() {
                return validator;
            }
        };
    }
}
