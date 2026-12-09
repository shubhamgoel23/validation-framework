package dev.fluentvalidation;

import java.util.*;
import java.util.function.*;
import java.util.regex.Pattern;

/** Dependency-free fluent object validation. Validators can be reused across instances. */
public final class ValidationFramework {
    private ValidationFramework() {}

    @FunctionalInterface public interface BiPredicate<V,T> { boolean test(V value, T root); }
    @FunctionalInterface public interface Rule<T> { void validate(T instance, String path, List<ValidationResult.ValidationError> errors); }

    public static <T> ValidationBuilder<T> validator() { return new ValidationBuilder<>(); }
    public static <T> ValidationBuilder<T> validator(T instance) { return new ValidationBuilder<>(instance); }

    public static final class ValidationBuilder<T> {
        private T instance;
        private final List<Rule<T>> rules = new ArrayList<>();
        public ValidationBuilder() {}
        public ValidationBuilder(T instance) { this.instance = instance; }
        public ValidationBuilder<T> instance(T value) { instance=value; return this; }
        public <V> RuleBuilder<T,V> ruleFor(String field, Function<T,V> getter) {
            return new RuleBuilder<>(this, normalize(field), getter);
        }
        public ValidationResult validate() { return validate(instance); }
        public ValidationResult validate(T value) {
            List<ValidationResult.ValidationError> errors=new ArrayList<>();
            if(value==null) errors.add(new ValidationResult.ValidationError("", "Object must not be null"));
            else for(Rule<T> rule:rules) rule.validate(value,"",errors);
            return new ValidationResult(errors);
        }
        private void add(Rule<T> rule) { rules.add(rule); }
    }

    private interface Check<T,V> { void apply(V value,T root,String path,List<ValidationResult.ValidationError> errors); }

    public static final class RuleBuilder<T,V> {
        private final String field;
        private final Function<T,V> getter;
        private final List<Check<T,V>> checks=new ArrayList<>();
        private final List<BiPredicate<V,T>> conditions=new ArrayList<>();
        private RuleBuilder(ValidationBuilder<T> owner,String field,Function<T,V> getter) {
            this.field=field; this.getter=Objects.requireNonNull(getter,"getter");
            owner.add((root,prefix,errors)->{
                String path=join(prefix,field); V value;
                try { value=this.getter.apply(root); }
                catch(RuntimeException ex) { errors.add(new ValidationResult.ValidationError(path,"Could not read field")); return; }
                for(Check<T,V> check:checks) check.apply(value,root,path,errors);
            });
        }
        public RuleBuilder<T,V> notNull(){return notNull("Must not be null");}
        public RuleBuilder<T,V> notNull(String message){return notNull((v,r)->true,message);}
        public RuleBuilder<T,V> notNull(BiPredicate<V,T> when,String message){
            return add((v,r)->v!=null,when,message,true);
        }
        /** Require a non-null, non-empty string, collection, map, or array. */
        public RuleBuilder<T,V> notEmpty(){return satisfiesIncludingNull((v,r)->hasContent(v),"Must not be empty");}
        /** Apply subsequent rules only when the predicate matches. */
        public RuleBuilder<T,V> when(BiPredicate<V,T> condition){conditions.add(Objects.requireNonNull(condition,"condition"));return this;}
        public RuleBuilder<T,V> matches(String regex,String message){return matches(regex,message,(v,r)->true);}
        public RuleBuilder<T,V> matches(String regex,String message,BiPredicate<V,T> when){
            Pattern p=Pattern.compile(regex);
            return satisfies((v,r)->v!=null && p.matcher(String.valueOf(v)).matches(),message,when);
        }
        public RuleBuilder<T,V> satisfies(Predicate<V> predicate,String message){return satisfies((v,r)->predicate.test(v),message);}
        public RuleBuilder<T,V> satisfies(Predicate<V> predicate,String message,BiPredicate<V,T> when){return satisfies((v,r)->predicate.test(v),message,when);}
        public RuleBuilder<T,V> satisfies(BiPredicate<V,T> predicate,String message){return satisfies(predicate,message,(v,r)->true);}
        public RuleBuilder<T,V> satisfies(BiPredicate<V,T> predicate,String message,BiPredicate<V,T> when){return add(predicate,when,message);}
        /** A custom rule that should also receive null values. */
        public RuleBuilder<T,V> satisfiesIncludingNull(BiPredicate<V,T> predicate,String message){return add(predicate,(v,r)->true,message,true);}
        public RuleBuilder<T,V> satisfiesIncludingNull(BiPredicate<V,T> predicate,String message,BiPredicate<V,T> when){return add(predicate,when,message,true);}
        public RuleBuilder<T,V> crossField(BiPredicate<V,T> predicate,String message){return satisfiesIncludingNull(predicate,message);}
        /** Reuse a group of rules for this property type. */
        public RuleBuilder<T,V> compose(Consumer<ValidationBuilder<V>> configure){
            return nested("",Function.identity(),configure);
        }
        private RuleBuilder<T,V> add(BiPredicate<V,T> predicate,BiPredicate<V,T> when,String message){
            return add(predicate,when,message,false);
        }
        private RuleBuilder<T,V> add(BiPredicate<V,T> predicate,BiPredicate<V,T> when,String message,boolean allowNull){
            Objects.requireNonNull(predicate,"predicate"); Objects.requireNonNull(when,"condition"); Objects.requireNonNull(message,"message");
            List<BiPredicate<V,T>> scope=new ArrayList<>(conditions);
            checks.add((value,root,path,errors)->{
                if(!conditionsMatch(scope,value,root) || !when.test(value,root) || (!allowNull && value==null))return;
                if(!predicate.test(value,root))errors.add(new ValidationResult.ValidationError(path,message));
            });
            return this;
        }
        /** Apply a child validator. Child errors use paths such as address.street. */
        public <C> RuleBuilder<T,V> nested(String childField,Function<V,C> childGetter,Consumer<ValidationBuilder<C>> configure){
            Objects.requireNonNull(childGetter,"childGetter"); ValidationBuilder<C> child=validator(); configure.accept(child);
            List<BiPredicate<V,T>> scope=new ArrayList<>(conditions);
            checks.add((value,root,path,errors)->{
                if(value==null || !conditionsMatch(scope,value,root))return;
                C nested;
                try{nested=childGetter.apply(value);}catch(RuntimeException ex){errors.add(new ValidationResult.ValidationError(join(path,childField),"Could not read field"));return;}
                if(nested!=null) for(Rule<C> rule:child.rules) rule.validate(nested,join(path,childField),errors);
            });
            return this;
        }
        /** Validate each collection item; element paths look like items[0].name. */
        public <E> RuleBuilder<T,V> forEach(String ignored,Function<V,? extends Iterable<E>> collection,Consumer<ValidationBuilder<E>> configure){
            Objects.requireNonNull(collection,"collection"); ValidationBuilder<E> elementValidator=validator(); configure.accept(elementValidator);
            List<BiPredicate<V,T>> scope=new ArrayList<>(conditions);
            checks.add((value,root,path,errors)->{
                if(value==null || !conditionsMatch(scope,value,root))return;
                Iterable<E> items;
                try{items=collection.apply(value);}catch(RuntimeException ex){errors.add(new ValidationResult.ValidationError(path,"Could not read collection"));return;}
                if(items==null)return;
                int index=0;
                for(E item:items){String itemPath=path+"["+index+"]";
                    for(Rule<E> rule:elementValidator.rules) rule.validate(item,itemPath,errors);
                    index++;
                }
            });
            return this;
        }
        private boolean conditionsMatch(List<BiPredicate<V,T>> scope,V value,T root){for(BiPredicate<V,T> condition:scope)if(!condition.test(value,root))return false;return true;}
    }

    /** Immutable validation outcome. */
    public static final class ValidationResult {
        private final List<ValidationError> errors;
        private ValidationResult(List<ValidationError> errors){this.errors=Collections.unmodifiableList(new ArrayList<>(errors));}
        public boolean isValid(){return errors.isEmpty();}
        public List<ValidationError> getErrors(){return errors;}
        public static final class ValidationError {
            private final String fieldPath,errorMessage;
            public ValidationError(String fieldPath,String errorMessage){this.fieldPath=fieldPath;this.errorMessage=errorMessage;}
            public String getFieldPath(){return fieldPath;}
            public String getErrorMessage(){return errorMessage;}
            @Override public String toString(){return fieldPath.isEmpty()?errorMessage:fieldPath+": "+errorMessage;}
        }
    }
    private static String normalize(String value){return value==null?"":value.trim();}
    private static String join(String a,String b){if(a==null||a.isEmpty())return normalize(b);if(b==null||b.isEmpty())return a;return a+"."+b;}
    private static boolean hasContent(Object value){
        if(value==null)return false;
        if(value instanceof CharSequence)return ((CharSequence)value).length()>0;
        if(value instanceof Collection<?>)return !((Collection<?>)value).isEmpty();
        if(value instanceof Map<?,?>)return !((Map<?,?>)value).isEmpty();
        if(value.getClass().isArray())return java.lang.reflect.Array.getLength(value)>0;
        return true;
    }
}
