package io.github.shubhamgoel23.fluentvalidation;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** Build a validator by declaring fields, nested payloads, collections, and conditions. */
public final class ValidatorBuilder<T> {
    @FunctionalInterface interface Rule<T> {
        void validate(T payload, String prefix, List<Violation> violations);
    }
    static final class RuleEntry<T> {
        final String path;
        final Rule<T> rule;
        final List<RuleDescription> descriptions;
        RuleEntry(String path, Rule<T> rule, List<RuleDescription> descriptions) { this.path = path; this.rule = rule; this.descriptions = descriptions; }
    }

    private final Class<T> targetType;
    private final List<RuleEntry<T>> rules = new ArrayList<>();

    ValidatorBuilder(Class<T> targetType) { this.targetType = Objects.requireNonNull(targetType, "targetType"); }

    /** Include rules from this payload type or one of its parent types. */
    public ValidatorBuilder<T> include(Validator<? super T> validator) {
        Objects.requireNonNull(validator, "validator");
        for (RuleEntry<? super T> entry : validator.rules) {
            @SuppressWarnings("unchecked") Rule<T> inherited = (Rule<T>) entry.rule;
            rules.add(new RuleEntry<>(entry.path, inherited, entry.descriptions));
        }
        return this;
    }

    /** Add one field and all of its rules in one readable block. */
    public <V> ValidatorBuilder<T> ruleFor(String path, Function<T, V> getter,
                                            Consumer<PropertyRules<V, T>> configure) {
        String field = requirePath(path);
        Objects.requireNonNull(getter, "getter");
        PropertyRules<V, T> propertyRules = new PropertyRules<>();
        configure.accept(propertyRules);
        List<PropertyRules.Check<V, T>> checks = propertyRules.snapshot();
        List<RuleDescription> descriptions = new ArrayList<>();
        for (PropertyRules.Description description : propertyRules.descriptions()) descriptions.add(new RuleDescription(field, description.rule, description.message, description.condition, description.parameters));
        rules.add(new RuleEntry<>(field, (payload, prefix, violations) -> {
            String fullPath = join(prefix, field);
            V value;
            try {
                value = getter.apply(payload);
            } catch (RuntimeException ex) {
                violations.add(new Violation(fullPath, "FieldRead", "Could not read field"));
                return;
            }
            List<Violation> fieldViolations = new ArrayList<>();
            for (PropertyRules.Check<V, T> check : checks) check.validate(value, payload, fullPath, fieldViolations);
            violations.addAll(fieldViolations);
        }, Collections.unmodifiableList(descriptions)));
        return this;
    }

    /** Replace all earlier rules at this path, including rules from included validators. */
    public <V> ValidatorBuilder<T> overrideRuleFor(String path, Function<T, V> getter,
                                                    Consumer<PropertyRules<V, T>> configure) {
        String field = requirePath(path);
        rules.removeIf(entry -> field.equals(entry.path));
        return ruleFor(field, getter, configure);
    }

    /** Apply a reusable validator to a nested object. Null children are skipped. */
    public <C> ValidatorBuilder<T> nested(String path, Function<T, C> getter, Validator<C> child) {
        String field = requirePath(path);
        Objects.requireNonNull(getter, "getter");
        Objects.requireNonNull(child, "child");
        List<RuleDescription> descriptions = new ArrayList<>();
        for (RuleDescription description : child.describe()) descriptions.add(description.under(field, null));
        rules.add(new RuleEntry<>(field, (payload, prefix, violations) -> {
            C value;
            try {
                value = getter.apply(payload);
            } catch (RuntimeException ex) {
                violations.add(new Violation(join(prefix, field), "FieldRead", "Could not read field"));
                return;
            }
            if (value != null) child.validateInto(value, join(prefix, field), violations);
        }, Collections.unmodifiableList(descriptions)));
        return this;
    }

    /** Apply a reusable validator to each collection item. */
    public <E> ValidatorBuilder<T> forEach(String path, Function<T, ? extends Iterable<E>> getter,
                                            Validator<E> elementValidator) {
        return forEach(path, getter, elementValidator, false, "Must not be null");
    }

    /** Apply a child validator to each item and reject null items with the supplied message. */
    public <E> ValidatorBuilder<T> forEachNotNull(String path, Function<T, ? extends Iterable<E>> getter,
                                                   Validator<E> elementValidator, String message) {
        return forEach(path, getter, elementValidator, true, message);
    }

    private <E> ValidatorBuilder<T> forEach(String path, Function<T, ? extends Iterable<E>> getter,
                                             Validator<E> elementValidator, boolean requireItem, String message) {
        String field = requirePath(path);
        Objects.requireNonNull(getter, "getter");
        Objects.requireNonNull(elementValidator, "elementValidator");
        Objects.requireNonNull(message, "message");
        List<RuleDescription> descriptions = new ArrayList<>();
        for (RuleDescription description : elementValidator.describe()) descriptions.add(description.under(field + "[]", null));
        if (requireItem) descriptions.add(new RuleDescription(field + "[]", "NotNull", message, null));
        rules.add(new RuleEntry<>(field, (payload, prefix, violations) -> {
            Iterable<E> values;
            try {
                values = getter.apply(payload);
            } catch (RuntimeException ex) {
                violations.add(new Violation(join(prefix, field), "FieldRead", "Could not read collection"));
                return;
            }
            if (values == null) return;
            int index = 0;
            for (E value : values) {
                String itemPath = joinIndex(join(prefix, field), index);
                if (value == null) {
                    if (requireItem) violations.add(new Violation(itemPath, "NotNull", message));
                } else {
                    elementValidator.validateInto(value, itemPath, violations);
                }
                index++;
            }
        }, Collections.unmodifiableList(descriptions)));
        return this;
    }

    /** Add dependent rules that run only when the condition matches. */
    public ValidatorBuilder<T> when(Predicate<T> condition, Consumer<ValidatorBuilder<T>> configure) {
        return when("custom condition", condition, configure);
    }

    /** Add dependent rules with an explicit, inventory-friendly condition label. */
    public ValidatorBuilder<T> when(String conditionLabel, Predicate<T> condition, Consumer<ValidatorBuilder<T>> configure) {
        Objects.requireNonNull(conditionLabel, "conditionLabel");
        Objects.requireNonNull(condition, "condition");
        ValidatorBuilder<T> branch = new ValidatorBuilder<>(targetType);
        configure.accept(branch);
        addConditionalRules(condition, branch, conditionLabel);
        return this;
    }

    /** Run exactly one rule branch based on the payload condition. */
    public ValidatorBuilder<T> when(Predicate<T> condition,
                                    Consumer<ValidatorBuilder<T>> whenTrue,
                                    Consumer<ValidatorBuilder<T>> otherwise) {
        return when("custom condition", condition, whenTrue, otherwise);
    }

    /** Run one exclusive branch and include the tested expression in rule descriptions. */
    public ValidatorBuilder<T> when(String conditionLabel, Predicate<T> condition,
                                    Consumer<ValidatorBuilder<T>> whenTrue,
                                    Consumer<ValidatorBuilder<T>> otherwise) {
        Objects.requireNonNull(conditionLabel, "conditionLabel");
        Objects.requireNonNull(condition, "condition");
        ValidatorBuilder<T> trueBranch = new ValidatorBuilder<>(targetType);
        ValidatorBuilder<T> falseBranch = new ValidatorBuilder<>(targetType);
        whenTrue.accept(trueBranch);
        otherwise.accept(falseBranch);
        addConditionalRules(condition, trueBranch, conditionLabel);
        addConditionalRules(condition.negate(), falseBranch, "NOT (" + conditionLabel + ")");
        return this;
    }

    /** Choose one exclusive rule branch by a payload value, such as its state or type. */
    public <K> ValidatorBuilder<T> whenCase(Function<T, K> selector, Consumer<CaseBuilder<T, K>> configure) {
        return whenCase("selector", selector, configure);
    }

    /** Choose one branch and name the payload field used as the discriminator for readable rule listings. */
    public <K> ValidatorBuilder<T> whenCase(String selectorPath, Function<T, K> selector, Consumer<CaseBuilder<T, K>> configure) {
        String selectorName = requirePath(selectorPath);
        Objects.requireNonNull(selector, "selector");
        CaseBuilder<T, K> cases = new CaseBuilder<>(targetType);
        configure.accept(cases);
        for (Map.Entry<K, ValidatorBuilder<T>> entry : cases.branches.entrySet()) {
            K key = entry.getKey();
            addConditionalRules(payload -> Objects.equals(selector.apply(payload), key), entry.getValue(), selectorName + " = " + String.valueOf(key));
        }
        if (cases.otherwise != null) {
            addConditionalRules(payload -> !cases.branches.containsKey(selector.apply(payload)), cases.otherwise, selectorName + " = otherwise");
        }
        return this;
    }

    /** Add a rule that compares several fields on the same payload. */
    public ValidatorBuilder<T> must(String path, Predicate<T> predicate, String message) {
        return must(path, "Must", predicate, message);
    }

    /** Add a cross-field rule with a stable name for inventories and diagnostics. */
    public ValidatorBuilder<T> must(String path, String ruleName, Predicate<T> predicate, String message) {
        String field = path == null ? "" : path.trim();
        Objects.requireNonNull(ruleName, "ruleName");
        if (ruleName.trim().isEmpty()) throw new IllegalArgumentException("ruleName must not be blank");
        String ruleCode = ruleName.trim();
        Objects.requireNonNull(predicate, "predicate");
        Objects.requireNonNull(message, "message");
        rules.add(new RuleEntry<>(field, (payload, prefix, violations) -> {
            if (!predicate.test(payload)) violations.add(new Violation(join(prefix, field), ruleCode, message));
        }, Collections.singletonList(new RuleDescription(field, ruleCode, message, null))));
        return this;
    }

    public Validator<T> build() {
        return new Validator<>(targetType, Collections.unmodifiableList(new ArrayList<>(rules)));
    }

    private void addConditionalRules(Predicate<T> condition, ValidatorBuilder<T> branch, String conditionLabel) {
        for (RuleEntry<T> entry : branch.rules) {
            rules.add(new RuleEntry<>(entry.path, (payload, prefix, violations) -> {
                if (condition.test(payload)) entry.rule.validate(payload, prefix, violations);
            }, withCondition(entry.descriptions, conditionLabel)));
        }
    }

    private static List<RuleDescription> withCondition(List<RuleDescription> descriptions, String condition) {
        List<RuleDescription> result = new ArrayList<>();
        for (RuleDescription description : descriptions) result.add(description.under("", condition));
        return Collections.unmodifiableList(result);
    }

    /** State or discriminator branches used by {@link #whenCase(Function, Consumer)}. */
    public static final class CaseBuilder<T, K> {
        private final Class<T> targetType;
        private final Map<K, ValidatorBuilder<T>> branches = new LinkedHashMap<>();
        private ValidatorBuilder<T> otherwise;

        private CaseBuilder(Class<T> targetType) { this.targetType = targetType; }

        public CaseBuilder<T, K> on(K key, Consumer<ValidatorBuilder<T>> configure) {
            if (branches.containsKey(key)) throw new IllegalArgumentException("Duplicate case: " + key);
            ValidatorBuilder<T> branch = new ValidatorBuilder<>(targetType);
            configure.accept(branch);
            branches.put(key, branch);
            return this;
        }

        public CaseBuilder<T, K> otherwise(Consumer<ValidatorBuilder<T>> configure) {
            if (otherwise != null) throw new IllegalStateException("otherwise branch already defined");
            otherwise = new ValidatorBuilder<>(targetType);
            configure.accept(otherwise);
            return this;
        }
    }

    private static String requirePath(String path) {
        if (path == null || path.trim().isEmpty()) throw new IllegalArgumentException("path must not be blank");
        return path.trim();
    }

    private static String join(String prefix, String path) {
        if (prefix == null || prefix.isEmpty()) return path == null ? "" : path;
        if (path == null || path.isEmpty()) return prefix;
        return prefix + "." + path;
    }

    private static String joinIndex(String path, int index) { return path + "[" + index + "]"; }

    /** Rules for one property. Null skips normal format checks; use notNull when required. */
    public static final class PropertyRules<V, T> {
        @FunctionalInterface interface Check<V, T> {
            void validate(V value, T payload, String path, List<Violation> violations);
        }
        static final class Description {
            final String rule, message, condition;
            final Map<String, Object> parameters;
            Description(String rule, String message, String condition, Map<String, Object> parameters) {
                this.rule = rule; this.message = message; this.condition = condition; this.parameters = parameters;
            }
        }

        private final List<Check<V, T>> checks = new ArrayList<>();
        private final List<Description> descriptions = new ArrayList<>();

        public PropertyRules<V, T> notNull() { return notNull("Must not be null"); }
        public PropertyRules<V, T> notNull(String message) {
            return add("NotNull", message, (value, payload) -> value != null, true);
        }
        public PropertyRules<V, T> notBlank() { return notBlank("Must not be blank"); }
        public PropertyRules<V, T> notBlank(String message) {
            return add("NotBlank", message, (value, payload) -> value instanceof CharSequence
                && !value.toString().trim().isEmpty(), true);
        }
        public PropertyRules<V, T> notEmpty() { return notEmpty("Must not be empty"); }
        public PropertyRules<V, T> notEmpty(String message) {
            return add("NotEmpty", message, (value, payload) -> hasContent(value), true);
        }
        public PropertyRules<V, T> email() { return matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$", "Must be a valid email address"); }
        public PropertyRules<V, T> matches(String regex, String message) {
            Pattern pattern = Pattern.compile(regex);
            return add("Pattern", message, (value, payload) -> value != null && pattern.matcher(String.valueOf(value)).matches(), false, Collections.<String, Object>singletonMap("regex", regex));
        }
        /** Validate a format only when a value is supplied; null and blank values pass. */
        public PropertyRules<V, T> matchesWhenPresent(String regex, String message) {
            Pattern pattern = Pattern.compile(regex);
            return add("Pattern", message, (value, payload) -> value == null
                || (value instanceof CharSequence && value.toString().trim().isEmpty())
                || pattern.matcher(String.valueOf(value)).matches(), false, Collections.<String, Object>singletonMap("regex", regex));
        }
        public PropertyRules<V, T> minLength(int minimum) {
            if (minimum < 0) throw new IllegalArgumentException("minimum must be >= 0");
            return add("Size", "Must contain at least " + minimum + " characters",
                (value, payload) -> value instanceof CharSequence && ((CharSequence) value).length() >= minimum, false, Collections.<String, Object>singletonMap("minimum", minimum));
        }
        public PropertyRules<V, T> maxLength(int maximum) {
            if (maximum < 0) throw new IllegalArgumentException("maximum must be >= 0");
            return add("Size", "Must contain at most " + maximum + " characters",
                (value, payload) -> value instanceof CharSequence && ((CharSequence) value).length() <= maximum, false, Collections.<String, Object>singletonMap("maximum", maximum));
        }
        public PropertyRules<V, T> must(Predicate<V> predicate, String message) {
            return must((value, payload) -> predicate.test(value), message);
        }
        public PropertyRules<V, T> must(BiPredicate<V, T> predicate, String message) {
            return add("Must", message, predicate, false);
        }
        /** Custom rule with a stable, human-readable name in rule inventories. */
        public PropertyRules<V, T> must(String ruleName, BiPredicate<V, T> predicate, String message) {
            if (ruleName == null || ruleName.trim().isEmpty()) throw new IllegalArgumentException("ruleName must not be blank");
            return add(ruleName.trim(), message, predicate, false);
        }
        public PropertyRules<V, T> mustIncludingNull(BiPredicate<V, T> predicate, String message) {
            return add("Must", message, predicate, true);
        }
        /** Run this block only if the condition on the current field and payload is true. */
        public PropertyRules<V, T> when(BiPredicate<V, T> condition, Consumer<PropertyRules<V, T>> configure) {
            return when("field condition", condition, configure);
        }
        /** Run field rules under a named condition so the rule inventory can explain when they apply. */
        public PropertyRules<V, T> when(String conditionLabel, BiPredicate<V, T> condition, Consumer<PropertyRules<V, T>> configure) {
            PropertyRules<V, T> branch = new PropertyRules<>();
            configure.accept(branch);
            List<Check<V, T>> branchChecks = branch.snapshot();
            for (Description d : branch.descriptions) descriptions.add(new Description(d.rule, d.message, conditionLabel, d.parameters));
            checks.add((value, payload, path, violations) -> {
                if (condition.test(value, payload))
                    for (Check<V, T> check : branchChecks) check.validate(value, payload, path, violations);
            });
            return this;
        }
        /** Run these rules only if all earlier rules for this property passed. */
        public PropertyRules<V, T> dependent(Consumer<PropertyRules<V, T>> configure) {
            PropertyRules<V, T> branch = new PropertyRules<>();
            configure.accept(branch);
            List<Check<V, T>> branchChecks = branch.snapshot();
            for (Description d : branch.descriptions) descriptions.add(new Description(d.rule, d.message, "when previous rules pass", d.parameters));
            checks.add((value, payload, path, violations) -> {
                if (violations.isEmpty())
                    for (Check<V, T> check : branchChecks) check.validate(value, payload, path, violations);
            });
            return this;
        }

        private List<Description> descriptions() { return Collections.unmodifiableList(new ArrayList<>(descriptions)); }

        private PropertyRules<V, T> add(String code, String message, BiPredicate<V, T> predicate, boolean allowNull) {
            return add(code, message, predicate, allowNull, Collections.<String, Object>emptyMap());
        }

        private PropertyRules<V, T> add(String code, String message, BiPredicate<V, T> predicate, boolean allowNull, Map<String, Object> parameters) {
            Objects.requireNonNull(predicate, "predicate");
            Objects.requireNonNull(message, "message");
            checks.add((value, payload, path, violations) -> {
                if (!allowNull && value == null) return;
                if (!predicate.test(value, payload)) violations.add(new Violation(path, code, message));
            });
            descriptions.add(new Description(code, message, null, Collections.unmodifiableMap(new LinkedHashMap<>(parameters))));
            return this;
        }

        private List<Check<V, T>> snapshot() { return Collections.unmodifiableList(new ArrayList<>(checks)); }
    }

    private static boolean hasContent(Object value) {
        if (value == null) return false;
        if (value instanceof CharSequence) return ((CharSequence) value).length() > 0;
        if (value instanceof Collection<?>) return !((Collection<?>) value).isEmpty();
        if (value instanceof Map<?, ?>) return !((Map<?, ?>) value).isEmpty();
        if (value.getClass().isArray()) return Array.getLength(value) > 0;
        return true;
    }
}
