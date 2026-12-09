package io.github.shubhamgoel23.fluentvalidation;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Human-readable metadata for one configured rule. Custom predicates are described by their supplied name/message. */
public final class RuleDescription {
    private final String path;
    private final String rule;
    private final String message;
    private final String condition;
    private final Map<String, Object> parameters;

    public RuleDescription(String path, String rule, String message, String condition) {
        this(path, rule, message, condition, Collections.emptyMap());
    }

    public RuleDescription(String path, String rule, String message, String condition, Map<String, ?> parameters) {
        this.path = path;
        this.rule = rule;
        this.message = message;
        this.condition = condition;
        this.parameters = Collections.unmodifiableMap(new LinkedHashMap<>(parameters));
    }
    public String getPath() { return path; }
    public String getRule() { return rule; }
    public String getMessage() { return message; }
    public String getCondition() { return condition; }
    /** Rule-specific settings such as min/max or regex, when applicable. */
    public Map<String, Object> getParameters() { return parameters; }
    RuleDescription under(String prefix, String condition) {
        String combinedPath = path == null || path.isEmpty() ? prefix : prefix.isEmpty() ? path : prefix + "." + path;
        String combinedCondition = this.condition == null ? condition : condition == null ? this.condition : condition + " AND " + this.condition;
        return new RuleDescription(combinedPath, rule, message, combinedCondition, parameters);
    }
}
