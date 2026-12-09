package io.github.shubhamgoel23.fluentvalidation.actuator;

import io.github.shubhamgoel23.fluentvalidation.Validator;
import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/** Named validators made visible through the Actuator endpoint. */
public final class ValidatorCatalog {
    private final Map<String, Validator<?>> validators = new TreeMap<>();

    public synchronized ValidatorCatalog register(String name, Validator<?> validator) {
        if (name == null || name.trim().isEmpty()) throw new IllegalArgumentException("name must not be blank");
        if (validator == null) throw new NullPointerException("validator");
        if (validators.putIfAbsent(name.trim(), validator) != null) throw new IllegalArgumentException("Validator already registered: " + name);
        return this;
    }

    synchronized Map<String, Validator<?>> snapshot() {
        return Collections.unmodifiableMap(new TreeMap<>(validators));
    }
}
