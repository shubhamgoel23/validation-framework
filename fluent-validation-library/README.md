# Fluent Validation

A small, code-first Java validation library for rules that depend on other fields,
request context, or reusable nested validators. The core has no runtime
dependencies and supports Java 8+. A separate adapter integrates with Spring's
`Validator` API and Spring Boot 3 (Java 17+).

For ordinary static payload constraints, Spring Boot's Jakarta Validation
annotations remain the standard option. This library is useful when rules are
conditional, cross-field, or easier to keep outside DTO classes. Jakarta
Validation supports cascaded object graphs and groups; Spring Boot wires its
provider through `spring-boot-starter-validation`.

## Build and test

From this directory, run the automated tests and build both artifacts:

```sh
mvn clean verify
```

Install them locally for another Maven project with `mvn install`.

## Define rules

```java
import dev.fluentvalidation.Validator;
import dev.fluentvalidation.ValidationResult;
import dev.fluentvalidation.Violation;
import java.util.Objects;

Validator<Address> addressValidator = Validator.forType(Address.class)
    .ruleFor("street", Address::getStreet,
        rules -> rules.notBlank().minLength(5).maxLength(120))
    .ruleFor("city", Address::getCity, rules -> rules.notBlank())
    .build();

Validator<User> userValidator = Validator.forType(User.class)
    .ruleFor("name", User::getName,
        rules -> rules.notBlank().minLength(2).maxLength(80))
    .ruleFor("email", User::getEmail,
        rules -> rules.notBlank().email())
    .nested("address", User::getAddress, addressValidator)
    .forEach("addresses", User::getAddresses, addressValidator)
    .must("confirmPassword",
        user -> Objects.equals(user.getPassword(), user.getConfirmPassword()),
        "Passwords must match")
    .build();

ValidationResult result = userValidator.validate(user);
if (!result.isValid()) {
    for (Violation violation : result.getViolations()) {
        System.out.println(violation.getPropertyPath() + ": " + violation.getMessage());
    }
}
```

Reusable validators can be included and extended. Parent-type rules are opt-in:

```java
Validator<User> commonUserRules = Validator.forType(User.class)
    .ruleFor("name", User::getName, rules -> rules.notBlank())
    .build();

Validator<User> createUserRules = Validator.forType(User.class)
    .include(commonUserRules)
    .ruleFor("email", User::getEmail, rules -> rules.notBlank().email())
    .build();
```

`include(...)` also accepts a validator for a parent payload type. This gives a
subtype the parent's rules only when you explicitly include them; omit
`include(...)` for an independent validator:

```java
Validator<Person> personRules = Validator.forType(Person.class)
    .ruleFor("name", Person::getName, rules -> rules.notBlank())
    .build();

Validator<Admin> adminRules = Validator.forType(Admin.class)
    .include(personRules)
    .ruleFor("adminCode", Admin::getAdminCode, rules -> rules.notBlank())
    .build();
```

To aggregate common rules and several state-specific sets, use `whenCase(...)`.
Each case is exclusive. `overrideRuleFor(...)` replaces all included rules for
one exact field path while keeping the parent's other rules:

```java
Validator<User> common = Validator.forType(User.class)
    .ruleFor("name", User::getName, rules -> rules.notBlank())
    .ruleFor("postalCode", User::getPostalCode, rules -> rules.notBlank())
    .build();

Validator<User> allStates = Validator.forType(User.class)
    .whenCase(User::getState, states -> states
        .on("OH", ohio -> ohio.include(common)
            .overrideRuleFor("postalCode", User::getPostalCode,
                rules -> rules.matchesWhenPresent("\\d{5}", "Ohio ZIP must be 5 digits")))
        .on("CA", california -> california.include(common)
            .overrideRuleFor("postalCode", User::getPostalCode,
                rules -> rules.matchesWhenPresent("\\d{5}(-\\d{4})?", "California ZIP format is invalid")))
        .otherwise(other -> other.include(common)))
    .build();
```

The common name rule remains active in every branch. Ohio allows a blank postal
code but checks five digits when supplied. California allows a blank code but
checks ZIP or ZIP+4 when supplied. Other states inherit the common required
check. Add more `.on(state, rules -> ...)` cases as needed.

Use `nested(...)` and `forEach(...)` to reference validators for child payload
types.

## Product type inside one payload

When the payload has a discriminator such as `productType`, define one named
validator per product type and select the matching one. Each named validator can
include shared rules and override only the fields that differ:

```java
Validator<ProductRequest> commonIdentity = Validator.forType(ProductRequest.class)
    .ruleFor("name", ProductRequest::getName, rules -> rules.notBlank())
    .ruleFor("sku", ProductRequest::getSku, rules -> rules.notBlank())
    .build();

Validator<ProductRequest> commonPricing = Validator.forType(ProductRequest.class)
    .ruleFor("priceCents", ProductRequest::getPriceCents,
        rules -> rules.must(price -> price >= 0, "Price cannot be negative"))
    .build();

Validator<ProductRequest> physical = Validator.forType(ProductRequest.class)
    .include(commonIdentity)
    .include(commonPricing)
    .overrideRuleFor("sku", ProductRequest::getSku, rules -> rules.notBlank()
        .dependent(dependent -> dependent.matches("[A-Z]{3}-\\d{4}", "Invalid physical SKU")))
    .ruleFor("weight", ProductRequest::getWeight,
        rules -> rules.must(weight -> weight > 0, "Weight must be positive"))
    .build();

Validator<ProductRequest> digital = Validator.forType(ProductRequest.class)
    .include(commonIdentity)
    .include(commonPricing)
    .overrideRuleFor("sku", ProductRequest::getSku, rules -> rules.notBlank()
        .dependent(dependent -> dependent.matches("DIG-\\d{6}", "Invalid digital SKU")))
    .ruleFor("downloadUrl", ProductRequest::getDownloadUrl, rules -> rules.notBlank())
    .build();

Validator<ProductRequest> productRules = Validator.forType(ProductRequest.class)
    .whenCase(ProductRequest::getProductType, types -> types
        .on("PHYSICAL", branch -> branch.include(physical))
        .on("DIGITAL", branch -> branch.include(digital))
        .otherwise(branch -> branch.include(commonIdentity).include(commonPricing)))
    .build();
```

This keeps shared identity and pricing rules separate from each product's rules.
An override replaces the entire rule set for that field, so each product rule
repeats `notBlank()` before its format check. Only the selected product
validator runs for a payload.

Rules are grouped by payload property. `notNull`, `notBlank`, `notEmpty`,
`email`, `matches`, `minLength`, `maxLength`, and `must` cover common checks;
`must` accepts either the property value or both the value and its root payload.
Null values skip format and custom checks by default. Use `notNull()` when a
value is required.

## Conditional and dependent rules

Put rules that depend on the payload in a named condition block. Put checks that
should run only after earlier checks on one property pass in `dependent`:

```java
Validator<User> validator = Validator.forType(User.class)
    .when(user -> "OH".equalsIgnoreCase(user.getState()), ohio ->
        ohio.nested("address", User::getAddress, ohioAddressValidator))
    .ruleFor("confirmPassword", User::getConfirmPassword, rules -> rules
        .notBlank()
        .dependent(dependent -> dependent.must(
            (confirm, user) -> confirm.equals(user.getPassword()),
            "Passwords must match")))
    .build();
```

`when` blocks may contain any rules, including nested objects and collections.
Nested rules report paths such as `address.city`; collection rules report paths
such as `addresses[1].postalCode`. Null nested objects and collection items are
skipped by default. Use `forEachNotNull(...)` when null collection items should
be rejected.

## Spring Boot integration

Add both artifacts to a Spring Boot application. The adapter artifact uses the
Spring Framework 6.1 validation API, which works with Spring Boot 3 applications:

```xml
<dependency>
  <groupId>dev.fluentvalidation</groupId>
  <artifactId>fluent-validation</artifactId>
  <version>1.0.0</version>
</dependency>
<dependency>
  <groupId>dev.fluentvalidation</groupId>
  <artifactId>fluent-validation-spring</artifactId>
  <version>1.0.0</version>
</dependency>
```

Expose the adapter as a Spring bean and register it with a binder:

```java
import dev.fluentvalidation.Validator;
import dev.fluentvalidation.spring.FluentValidatorAdapter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.InitBinder;

@Configuration
class ValidationConfiguration {
@Bean
FluentValidatorAdapter<CreateUserRequest> createUserSpringValidator(
        Validator<CreateUserRequest> createUserValidator) {
    return new FluentValidatorAdapter<>(createUserValidator);
}
}

@ControllerAdvice
class ValidationAdvice {
    private final FluentValidatorAdapter<CreateUserRequest> validator;

    ValidationAdvice(FluentValidatorAdapter<CreateUserRequest> validator) {
        this.validator = validator;
    }

@InitBinder
void addFluentValidator(WebDataBinder binder) {
    binder.addValidators(validator);
}
}
```

`FluentValidatorAdapter` implements `org.springframework.validation.Validator`, so Spring
can add its violations to the request's `BindingResult` and expose them through
the normal MVC error flow. It maps property paths, error codes, and messages.

## Artifacts

- `dev.fluentvalidation:fluent-validation`: Java 8 core, no runtime dependencies.
- `dev.fluentvalidation:fluent-validation-spring`: Spring adapter, Java 17+.

The Maven build runs both modules' JUnit tests with `mvn clean verify`.
