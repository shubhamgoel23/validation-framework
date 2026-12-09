package io.github.shubhamgoel23.fluentvalidation.autoconfigure;

import io.github.shubhamgoel23.fluentvalidation.Validator;
import io.github.shubhamgoel23.fluentvalidation.spring.CompositeFluentValidator;
import io.github.shubhamgoel23.fluentvalidation.spring.FluentValidatorAdapter;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/** Connects user-declared core validators to Spring MVC without adapter bean boilerplate. */
@AutoConfiguration
@ConditionalOnClass(FluentValidatorAdapter.class)
public class FluentValidationAutoConfiguration {
    @Bean
    @ConditionalOnBean(Validator.class)
    @ConditionalOnMissingBean(CompositeFluentValidator.class)
    CompositeFluentValidator fluentValidationCompositeValidator(ObjectProvider<Validator<?>> validators) {
        List<FluentValidatorAdapter<?>> adapters = new ArrayList<>();
        validators.orderedStream().forEach(validator -> adapters.add(adapt(validator)));
        return new CompositeFluentValidator(adapters);
    }

    private static <T> FluentValidatorAdapter<T> adapt(Validator<?> validator) {
        @SuppressWarnings("unchecked") Validator<T> typedValidator = (Validator<T>) validator;
        return new FluentValidatorAdapter<>(typedValidator);
    }

}
