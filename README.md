# Fluent Validation

A small, code-first Java validation library for rules that depend on other fields,
request context, or reusable nested validators. Licensed under Apache-2.0. The core has no runtime
dependencies and supports Java 8+. A separate adapter integrates with Spring's
`Validator` API and Spring Boot 4.2 / Spring Framework 7.1 (Java 17+).

For a complete contract in one place, define simple and conditional rules with
this DSL. The metadata listing describes those same rules. Jakarta annotations
are optional; no Jakarta Validation provider is required by this library.

## Build and test

Build all modules with Java 17+ and Maven 3.6.3 or newer:

```sh
mvn clean verify
```

Install them locally for another Maven project with `mvn install`.

## Define rules

```java
import io.github.shubhamgoel23.fluentvalidation.Validator;
import io.github.shubhamgoel23.fluentvalidation.ValidationException;
import io.github.shubhamgoel23.fluentvalidation.ValidationProblem;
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

try {
    userValidator.validate(user).orThrow();
} catch (ValidationException error) {
    ValidationProblem problem = error.getProblem();
    // Serialize, return, or log this structured problem once.
}
```

The framework-neutral `ValidationProblem` matches the RFC 9457 Problem Details
envelope and adds an `errors` extension. It can be logged, returned from a
plain Java service, or mapped by the Spring adapter. It contains no rejected
payload values.

```json
{
  "type": "urn:fluentvalidation:validation-error",
  "title": "Validation failed",
  "status": 400,
  "detail": "One or more fields are invalid.",
  "errors": [
    { "path": "applicants[1].email", "code": "Email", "message": "Must be a valid email address" }
  ]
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

## Quick Spring Boot setup

Add the starter to a Spring Boot application that already uses Spring MVC:

```xml
<dependency>
  <groupId>io.github.shubhamgoel23</groupId>
  <artifactId>fluent-validation-spring-boot-starter</artifactId>
  <version>1.0.3</version>
</dependency>
```

Define the rules as a `Validator<T>` bean and put Spring's `@Validated` on the
request body. The starter wires the validator into MVC automatically:

```java
import io.github.shubhamgoel23.fluentvalidation.Validator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.validation.annotation.Validated;

public record SignupRequest(String name, String email) {}

@Configuration
class SignupValidation {
    @Bean
    Validator<SignupRequest> signupValidator() {
        return Validator.forType(SignupRequest.class)
            .ruleFor("name", SignupRequest::name, rules -> rules.notBlank().minLength(2))
            .ruleFor("email", SignupRequest::email, rules -> rules.notBlank().email())
            .build();
    }
}

@RestController
class SignupController {
    @PostMapping("/signup")
    void signup(@Validated @RequestBody SignupRequest request) {
        // Reached only when the request passes validation.
    }
}
```

For example, posting `{"name":"","email":"not-an-email"}` to `/signup`
fails request validation and Spring returns its normal validation error
response. No adapter bean, binder setup, or manual result loop is needed. See
the sections below for RFC 9457 error mapping, nested rules, conditions, and
Actuator rule inspection.

## Spring Boot integration

For a Spring Boot application, add the starter. It pulls in the core and Spring
adapter, then uses Spring Boot auto-configuration to discover your
`Validator<T>` beans and register their composite with Spring MVC. You do not
need to create `FluentValidatorAdapter` beans or register them with a binder.

```xml
<dependency>
  <groupId>io.github.shubhamgoel23</groupId>
  <artifactId>fluent-validation-spring-boot-starter</artifactId>
  <version>1.0.3</version>
</dependency>
```

Define each payload validator as a regular bean. Keep the rules in one DSL
validator, and use `@Valid` on request parameters to ask Spring MVC to run it:

```java
@Configuration
class RequestValidationConfiguration {
    @Bean
    Validator<CreateUserRequest> createUserValidator() {
        return Validator.forType(CreateUserRequest.class)
            .ruleFor("name", CreateUserRequest::getName,
                rules -> rules.notBlank().minLength(2))
            .ruleFor("email", CreateUserRequest::getEmail,
                rules -> rules.notBlank().email())
            .build();
    }
}

@PostMapping("/users")
void create(@Valid @RequestBody CreateUserRequest request) {
    // Spring MVC invokes the configured validator before entering this method.
}
```

The starter backs off when you provide your own `CompositeFluentValidator` or
MVC configurer. When multiple `Validator<T>` beans exist, it combines them;
validators only apply to payload classes they support. The Boot integration is
optional: plain Java users can depend on `fluent-validation`, and Spring users
who want only the adapter can depend on `fluent-validation-spring`.

Map validation failures to Spring's RFC 9457 `ProblemDetail` using the
`FluentValidationProblemDetails` mapper from `fluent-validation-spring`. Keep
exception handling application-owned so the API can choose its response policy:

```java
@RestControllerAdvice
class ApiValidationAdvice {
    @ExceptionHandler(ValidationException.class)
    ProblemDetail handle(ValidationException error) {
        return FluentValidationProblemDetails.from(error.getProblem());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail handle(MethodArgumentNotValidException error) {
        return FluentValidationProblemDetails.from(error.getBindingResult());
    }
}
```

Both paths use the same `{path, code, message}` error entries. Spring's
`ProblemDetail` provides the RFC 9457 envelope; enable MVC Problem Details with
`spring.mvc.problemdetails.enabled=true` if desired.

## Artifacts

- `io.github.shubhamgoel23:fluent-validation`: Java 8 core, no runtime dependencies.
- `io.github.shubhamgoel23:fluent-validation-spring`: Spring Framework adapter and `ProblemDetail` mapper (Java 17+).
- `io.github.shubhamgoel23:fluent-validation-spring-boot-starter`: recommended Spring Boot integration; auto-configuration is provided by a separate `fluent-validation-spring-boot-autoconfigure` module.
- `io.github.shubhamgoel23:fluent-validation-actuator`: optional Actuator rule inventory endpoint.
- `io.github.shubhamgoel23:fluent-validation-test`: AssertJ assertions for validation results; add it with test scope.

The Boot modules use the Spring Boot 4.2 dependency line. The full Maven
reactor build runs tests in every module with `mvn clean verify`.

### Publish to Maven Central

The root POM has a `central-release` profile that attaches source and Javadoc
JARs, signs the publication artifacts, and stages them through Sonatype's
Central Publisher Portal. Before publishing, the project must have an explicit
license in its POM, and the publisher must verify the `io.github.shubhamgoel23`
namespace in Central. Add these GitHub Actions secrets after creating a Central
user token and an armored GPG private key:

- `CENTRAL_USERNAME` and `CENTRAL_PASSWORD`: Central user-token values.
- `CENTRAL_GPG_PRIVATE_KEY` and `CENTRAL_GPG_PASSPHRASE`: signing key and its passphrase.

Pushing a `v<version>` tag creates or updates a GitHub Release with the six
module JARs through the **GitHub Release** workflow. Maven Central publishing
uses the separate **Publish to Maven Central** workflow and still requires
publishing the validated deployment in the Central Portal.

After merging the publishing setup and creating a `v<version>` Git tag, run the
**Publish to Maven Central** workflow. It checks out `main`, confirms the
matching release tag exists, and submits a signed bundle for validation. It
does not publish automatically; review and publish the validated deployment in
the Central Portal. See the [Central Maven publishing guide](https://central.sonatype.org/publish/publish-portal-maven/).

Version `1.0.0` is published to Maven Central. Version `1.0.1` corrected the
project and SCM links; version `1.0.2` added the visual Actuator rule explorer.
Version `1.0.3` shows an empty rule inventory before validators are registered.
Consumers can use any release without adding a custom repository URL.

### Inspect all configured rules

Add the optional Actuator integration and Spring Boot's Actuator starter. The
integration auto-discovers named `Validator<T>` beans and creates the catalog
and endpoint; there is no catalog or endpoint bean to write manually.

```xml
<dependency>
  <groupId>io.github.shubhamgoel23</groupId>
  <artifactId>fluent-validation-actuator</artifactId>
  <version>1.0.3</version>
</dependency>
<dependency>
  <groupId>org.springframework.boot</groupId>
  <artifactId>spring-boot-starter-actuator</artifactId>
</dependency>
```

Expose the endpoint explicitly:

```properties
management.endpoints.web.exposure.include=health,info,fluentvalidation
```

`GET /actuator/fluentvalidation` lists validator target types, field paths,
rule names, parameters (such as regexes and length bounds), messages, and branch
conditions. Name discriminators for clear branches with
`whenCase("state", User::getState, ...)`; use `when("age >= 18", ...)` to label
custom condition blocks. Java predicates remain opaque, so provide meaningful
rule names and messages. The endpoint reports definitions only, never payload
values. Actuator exposure remains controlled by the application's standard
management endpoint settings.

The same Actuator module also includes a read-only visual rule explorer at
`/actuator/fluentvalidation-ui`. Add its endpoint ID to the exposure list to
enable it:

```properties
management.endpoints.web.exposure.include=health,info,fluentvalidation,fluentvalidation-ui
```

The explorer lets developers search validators and fields, filter conditional
and nested rules, inspect rule parameters, and open the JSON inventory. It adds
no UI dependencies and reads the same endpoint data. Keep it behind the same
authentication and network controls as your other management endpoints.

For AssertJ test support, add `fluent-validation-test` with test scope and use
`ValidationResultAssert.assertThat(result)` to assert violations by path, code,
and message.

## End-to-end payload example

This example keeps shared rules, nested rules, collection rules, state-specific
requirements, and product-specific requirements together in one validator.
`productType` and `state` are fields on the request payload.

```java
Validator<Application> applicationRules = Validator.forType(Application.class)
    // Common rules apply in every state and product branch.
    .nested("address", Application::getAddress, addressRules)
    .forEach("applicants", Application::getApplicants, applicantRules)
    .ruleFor("confirmPassword", Application::getConfirmPassword, rules -> rules
        .notBlank()
        .dependent(dependent -> dependent.must("PasswordsMatch",
            (confirm, request) -> Objects.equals(confirm, request.getPassword()),
            "Passwords must match")))
    // State branches are exclusive. OH makes postal code optional, but validates
    // its format when supplied. WI requires a second applicant.
    .whenCase("state", Application::getState, states -> states
        .on("OH", ohio -> ohio.ruleFor("address.postalCode",
            request -> request.getAddress() == null ? null : request.getAddress().getPostalCode(),
            rules -> rules.matchesWhenPresent("\\d{5}", "Ohio ZIP must be 5 digits")))
        .on("WI", wisconsin -> wisconsin.must("applicants[1]", "SecondaryApplicantRequired",
            request -> request.getApplicants() != null
                && request.getApplicants().size() > 1
                && request.getApplicants().get(1) != null,
            "Wisconsin requires a secondary applicant")))
    // Product branches are also exclusive and read productType from this payload.
    .whenCase("productType", Application::getProductType, products -> products
        .on("PHYSICAL", physical -> physical.ruleFor("weight", Application::getWeight,
            rules -> rules.must(weight -> weight > 0, "Weight must be positive")))
        .on("DIGITAL", digital -> digital.ruleFor("downloadUrl", Application::getDownloadUrl,
            rules -> rules.notBlank("Digital products need a download URL"))))
    .build();
```

Use the same immutable validator for execution and documentation:

```java
ValidationResult result = applicationRules.validate(request);
List<RuleDescription> inventory = applicationRules.describe();
```

`describe()` includes paths such as `address.street` and `applicants[].email`,
rule parameters such as regexes, and conditions such as `state = OH` or
`productType = DIGITAL`. Actual failures keep indexed paths like
`applicants[1].email`.

### Design notes

- A built validator is the single source for validation and rule metadata. There
  is no second annotation set that can drift from runtime behavior.
- `include(...)` is explicit. Conditional branches run exclusively; put common
  rules outside them when they always apply, or include a common validator in
  each branch when the branch should be independently reusable.
- `overrideRuleFor(...)` replaces every earlier rule at that exact path. Use it
  when a state or product truly changes a field's rule, and restate any common
  constraint that should remain.
- Optional format rules skip null values. `notNull()` or `notBlank()` makes a
  field required; `matchesWhenPresent(...)` validates format only when present.
- Java predicates cannot be reverse-engineered into readable expressions.
  Give custom rules stable names and meaningful messages, and use labeled
  `when(...)` overloads or named `whenCase(...)` selectors for conditions.
- The Actuator inventory includes only validators registered in
  `ValidatorCatalog`. Expose the endpoint deliberately and protect it according
  to your environment's management endpoint policy.
