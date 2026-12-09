# Fluent Validation Framework

A Java library with no runtime dependencies for defining reusable object validation rules with a fluent API. Requires Java 8 or newer.

## Install

From this directory, run `mvn clean verify` to run the automated JUnit suite and
build the library. Run `mvn install` to add it to your local Maven repository.
For another Maven project, use:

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

Use `when` to scope a group of rules to a parent condition, including nested
validators:

```java
validator.ruleFor("address", User::getAddress)
    .when((address, user) -> "OH".equalsIgnoreCase(user.getState()))
    .compose(address -> address.ruleFor("postalCode", Address::getPostalCode)
        .matches("\\d{5}", "Ohio postal code must be 5 digits"));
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
Conditional rules run only when their condition returns true. `when(...)` scopes
all rules added after it on that property. Chained `satisfies`
and `matches` checks skip null values; use `.notNull()` or
`.satisfiesIncludingNull(...)` when null itself must be checked. `notEmpty()`
supports strings, collections, maps, and arrays. A null collection or nested
object is skipped by its child validator; add `.notNull()` when it is required.
`ValidationResult` exposes `isValid()` and an immutable `getErrors()` list. Each
error has `getFieldPath()` and `getErrorMessage()`.

## Automated tests

Run `mvn clean verify` to compile and execute the JUnit test suite. It covers
basic rules, null handling, nested and nested-collection paths, conditional and
cross-field rules, Ohio-specific nested rules, validator reuse, and immutable
results.
