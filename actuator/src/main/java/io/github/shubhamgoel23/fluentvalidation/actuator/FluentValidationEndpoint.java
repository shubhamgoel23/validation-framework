package io.github.shubhamgoel23.fluentvalidation.actuator;

import io.github.shubhamgoel23.fluentvalidation.RuleDescription;
import io.github.shubhamgoel23.fluentvalidation.Validator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.boot.actuate.endpoint.annotation.Endpoint;
import org.springframework.boot.actuate.endpoint.annotation.ReadOperation;

/** Read-only inventory of registered validation rules; no payload values are exposed. */
@Endpoint(id = "fluentvalidation")
public final class FluentValidationEndpoint {
    private final ValidatorCatalog catalog;

    public FluentValidationEndpoint(ValidatorCatalog catalog) { this.catalog = catalog; }

    @ReadOperation
    public Map<String, Object> validators() {
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<String, Validator<?>> entry : catalog.snapshot().entrySet()) {
            Validator<?> validator = entry.getValue();
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("targetType", validator.getTargetType().getName());
            List<Map<String, Object>> rules = validator.describe().stream().map(FluentValidationEndpoint::toMap).collect(Collectors.toList());
            details.put("rules", rules);
            result.put(entry.getKey(), details);
        }
        return result;
    }

    private static Map<String, Object> toMap(RuleDescription rule) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("path", rule.getPath());
        map.put("rule", rule.getRule());
        map.put("message", rule.getMessage());
        if (!rule.getParameters().isEmpty()) map.put("parameters", rule.getParameters());
        if (rule.getCondition() != null) map.put("condition", rule.getCondition());
        return map;
    }
}
