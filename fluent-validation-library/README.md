# Fluent Validation Framework

A dependency-free Java library for defining reusable object validation rules with a fluent API. Requires Java 8 or newer.

## Install

Build and install locally with `mvn install`. For another Maven project, use:

```xml
<dependency>
  <groupId>dev.fluentvalidation</groupId>
  <artifactId>fluent-validation</artifactId>
  <version>1.0.0</version>
</dependency>
```

## Usage

```java
import dev.fluentvalidation.ValidationFramework;

ValidationFramework.ValidationBuilder<User> validator = ValidationFramework.validator();
validator.ruleFor("name", User::getName)
    .notNull()
    .satisfies(name -> name.length() >= 2, "Name must be at least 2 characters long");
validator.ruleFor("email", User::getEmail)
    .notNull()
    .matches("^[^@]+@[^@]+\\.[^@]+$", "Must be a valid email address");

ValidationFramework.ValidationResult result = validator.validate(user);
if (!result.isValid()) {
    for (ValidationFramework.ValidationResult.ValidationError error : result.getErrors()) {
        System.out.println(error.getFieldPath() + ": " + error.getErrorMessage());
    }
}
```

Rules can inspect the root object for conditional and cross-field validation:

```java
validator.ruleFor("confirmPassword", User::getConfirmPassword)
    .satisfies((confirm, user) -> confirm != null && confirm.equals(user.getPassword()),
        "Passwords must match", (confirm, user) -> user.isChangingPassword());
validator.ruleFor("license", User::getDrivingLicense)
    .notNull((license, user) -> user.getAge() >= 18, "License is required for adults");
```

Nested and collection rules use child validators and retain full paths. Child
validators can be composed and reused:

```java
Consumer<ValidationFramework.ValidationBuilder<Address>> addressRules = address -> {
    address.ruleFor("street", Address::getStreet)
        .notNull().satisfies(s -> s.length() >= 5, "Street must be at least 5 characters");
    address.ruleFor("city", Address::getCity).notNull();
};
validator.ruleFor("address", User::getAddress).notNull().compose(addressRules);

validator.ruleFor("phoneNumbers", User::getPhoneNumbers)
    .forEach("", phones -> phones, phone -> {
        phone.ruleFor("", value -> value)
            .matches("\\d{10}", "Must be a 10-digit number");
    });
```

Complex rules can combine parent conditions, cross-field comparisons, nested data,
and collection constraints:

```java
validator.ruleFor("confirmPassword", User::getConfirmPassword)
    .crossField((confirm, user) -> confirm != null && confirm.equals(user.getPassword()),
        "Passwords must match")
    .satisfies(confirm -> confirm.length() >= 12, "Use at least 12 characters",
        (confirm, user) -> user.isChangingPassword());

validator.ruleFor("addresses", User::getAddresses)
    .forEach("", addresses -> addresses, address -> address
        .ruleFor("postalCode", Address::getPostalCode)
        .matches("[0-9]{5}", "Must be a 5-digit postal code"));
```

Collection errors include indexes (for example, `addresses[1].postalCode`).
Conditional rules run only when their `when` predicate returns true. A null
collection or nested object is skipped by its child validator; add `.notNull()`
when it is required. `ValidationResult` exposes `isValid()` and an immutable
`getErrors()` list. Each error has `getFieldPath()` and `getErrorMessage()`.

## Run the regression checks

The test suite has no test-framework dependency. Run it with `./run-tests.sh`.
It covers ordinary and custom predicates, nested and nested-collection paths,
null handling, conditional and cross-field rules, validator reuse, and immutable
results.
