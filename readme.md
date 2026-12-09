# Fluent Validation

A code-first Java validation library for payloads, with reusable nested validators,
conditional and dependent rules, and a Spring adapter.

```java
import dev.fluentvalidation.ValidationException;
import dev.fluentvalidation.ValidationProblem;
import dev.fluentvalidation.Validator;

Validator<Address> addressRules = Validator.forType(Address.class)
    .ruleFor("street", Address::getStreet, rules -> rules.notBlank().minLength(5))
    .ruleFor("city", Address::getCity, rules -> rules.notBlank())
    .build();

Validator<User> userRules = Validator.forType(User.class)
    .ruleFor("name", User::getName, rules -> rules.notBlank().minLength(2))
    .ruleFor("email", User::getEmail, rules -> rules.notBlank().email())
    .nested("address", User::getAddress, addressRules)
    .when(user -> "OH".equalsIgnoreCase(user.getState()), ohio ->
        ohio.ruleFor("stateLicense", User::getStateLicense, rules -> rules.notBlank()))
    .build();

try {
    userRules.validate(user).orThrow();
} catch (ValidationException error) {
    ValidationProblem problem = error.getProblem();
    // Use the same structured problem in plain Java or map it to Spring ProblemDetail.
}
```

The core has no runtime dependencies and supports Java 8+. The Spring adapter
supports Spring Boot 3 applications and maps the same errors to RFC 9457
`ProblemDetail`. The optional Actuator module lists configured rules.

For one payload class with a `productType` field, define named validators and
select them with `whenCase(...)`. See the [product-type example](fluent-validation-library/README.md#product-type-inside-one-payload).

Run all module tests and build the artifacts:

```sh
cd fluent-validation-library
mvn clean verify
```

See the [library guide](fluent-validation-library/README.md) for conditional,
collection, dependent-rule, and Spring MVC examples.
