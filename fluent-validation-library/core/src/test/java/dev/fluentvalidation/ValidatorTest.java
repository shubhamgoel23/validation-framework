package dev.fluentvalidation;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ValidatorTest {
    static final class Address {
        private final String city, postalCode;
        Address(String city, String postalCode) { this.city = city; this.postalCode = postalCode; }
        String getCity() { return city; }
        String getPostalCode() { return postalCode; }
    }
    static final class User {
        private String name, email, password, confirm, state, license, postalCode;
        private int age;
        private Address address;
        private List<Address> addresses;
        String getName() { return name; }
        String getEmail() { return email; }
        String getPassword() { return password; }
        String getConfirm() { return confirm; }
        String getState() { return state; }
        String getLicense() { return license; }
        String getPostalCode() { return postalCode; }
        int getAge() { return age; }
        Address getAddress() { return address; }
        List<Address> getAddresses() { return addresses; }
    }
    static class Person { private String name; String getName() { return name; } }
    static final class Admin extends Person { private String adminCode; String getAdminCode() { return adminCode; } }
    static final class ProductPayload {
        private String productType, name, sku, downloadUrl;
        private int weight, priceCents;
        String getProductType() { return productType; }
        String getName() { return name; }
        String getSku() { return sku; }
        String getDownloadUrl() { return downloadUrl; }
        int getWeight() { return weight; }
        int getPriceCents() { return priceCents; }
    }

    @Test void validatesCommonRulesAndAvoidsNullPointerFailures() {
        Validator<User> validator = Validator.forType(User.class)
            .ruleFor("name", User::getName, rules -> rules.notBlank().minLength(2).maxLength(40))
            .ruleFor("email", User::getEmail, rules -> rules.notBlank().email())
            .build();
        User user = new User();
        ValidationResult result = validator.validate(user);
        assertEquals(Arrays.asList("name", "email"), paths(result));
        assertEquals("NotBlank", result.getViolations().get(0).getCode());
    }

    @Test void validatesNestedObjectsAndCollectionsWithFullPaths() {
        Validator<Address> addressValidator = Validator.forType(Address.class)
            .ruleFor("city", Address::getCity, rules -> rules.notBlank())
            .ruleFor("postalCode", Address::getPostalCode, rules -> rules.matches("\\d{5}", "Use 5 digits"))
            .build();
        Validator<User> validator = Validator.forType(User.class)
            .nested("address", User::getAddress, addressValidator)
            .forEachNotNull("addresses", User::getAddresses, addressValidator, "Address cannot be null")
            .build();
        User user = new User();
        user.address = new Address("", "bad");
        user.addresses = Arrays.asList(null, new Address("", "x"));
        assertEquals(Arrays.asList("address.city", "address.postalCode", "addresses[0]", "addresses[1].city", "addresses[1].postalCode"),
            paths(validator.validate(user)));
    }

    @Test void supportsParentConditionsAndDependentRules() {
        Validator<User> validator = Validator.forType(User.class)
            .when(user -> user.getAge() >= 18, adults -> adults
                .ruleFor("license", User::getLicense, rules -> rules.notBlank("License required for adults")))
            .ruleFor("confirm", User::getConfirm, rules -> rules.notBlank()
                .dependent(dependent -> dependent.must((confirm, user) -> confirm.equals(user.getPassword()), "Passwords differ")))
            .build();
        User user = new User();
        user.age = 20;
        user.confirm = "";
        ValidationResult invalid = validator.validate(user);
        assertEquals(Arrays.asList("license", "confirm"), paths(invalid));
        user.age = 16;
        user.license = "L1";
        user.confirm = "same";
        user.password = "same";
        assertTrue(validator.validate(user).isValid());
    }

    @Test void supportsStateSpecificNestedValidation() {
        Validator<Address> ohioAddress = Validator.forType(Address.class)
            .ruleFor("postalCode", Address::getPostalCode, rules -> rules.matches("\\d{5}", "Ohio postal code must be 5 digits"))
            .build();
        Validator<User> validator = Validator.forType(User.class)
            .ruleFor("address", User::getAddress, rules -> rules.notNull())
            .when(user -> "OH".equalsIgnoreCase(user.getState()), ohio ->
                ohio.nested("address", User::getAddress, ohioAddress))
            .build();
        User user = new User();
        user.state = "OH";
        user.address = new Address("Columbus", "bad");
        assertEquals(Collections.singletonList("address.postalCode"), paths(validator.validate(user)));
        user.state = "CA";
        assertTrue(validator.validate(user).isValid());
    }

    @Test void validatesCrossFieldRulesAndReturnsImmutableResults() {
        Validator<User> validator = Validator.forType(User.class)
            .must("confirm", user -> Objects.equals(user.getPassword(), user.getConfirm()), "Passwords must match")
            .build();
        User user = new User(); user.password = "one"; user.confirm = "two";
        ValidationResult result = validator.validate(user);
        assertEquals(Collections.singletonList("confirm"), paths(result));
        assertThrows(UnsupportedOperationException.class, () -> result.getViolations().clear());
        assertEquals("", validator.validate(null).getViolations().get(0).getPropertyPath());
    }

    @Test void composesReusableValidatorsForTheSamePayloadType() {
        Validator<User> common = Validator.forType(User.class)
            .ruleFor("name", User::getName, rules -> rules.notBlank())
            .build();
        Validator<User> createUser = Validator.forType(User.class)
            .include(common)
            .ruleFor("email", User::getEmail, rules -> rules.notBlank().email())
            .build();
        assertEquals(Arrays.asList("name", "email"), paths(createUser.validate(new User())));
    }

    @Test void combinesCommonAndStateSpecificValidators() {
        Validator<User> common = Validator.forType(User.class)
            .ruleFor("name", User::getName, rules -> rules.notBlank())
            .ruleFor("postalCode", User::getPostalCode, rules -> rules.notBlank())
            .build();
        Validator<User> all = Validator.forType(User.class)
            .whenCase(User::getState, states -> states
                .on("OH", branch -> branch.include(common).overrideRuleFor("postalCode", User::getPostalCode,
                    rules -> rules.matchesWhenPresent("\\d{5}", "Ohio postal codes must be 5 digits")))
                .on("CA", branch -> branch.include(common).overrideRuleFor("postalCode", User::getPostalCode,
                    rules -> rules.matchesWhenPresent("\\d{5}(-\\d{4})?", "California ZIP format is invalid")))
                .otherwise(branch -> branch.include(common)))
            .build();

        User user = new User(); user.name = "Sam"; user.state = "OH"; user.postalCode = "";
        assertTrue(all.validate(user).isValid());
        user.postalCode = "12345-6789";
        assertEquals(Collections.singletonList("postalCode"), paths(all.validate(user)));
        user.state = "CA";
        assertTrue(all.validate(user).isValid());
        user.state = "NY";
        user.postalCode = "";
        assertEquals(Collections.singletonList("postalCode"), paths(all.validate(user)));
        user.postalCode = "12345-6789";
        assertTrue(all.validate(user).isValid());
    }

    @Test void inheritsParentRulesOnlyWhenExplicitlyIncluded() {
        Validator<Person> parent = Validator.forType(Person.class)
            .ruleFor("name", Person::getName, rules -> rules.notBlank())
            .build();
        Validator<Admin> inheriting = Validator.forType(Admin.class)
            .include(parent)
            .ruleFor("adminCode", Admin::getAdminCode, rules -> rules.notBlank())
            .build();
        Validator<Admin> independent = Validator.forType(Admin.class)
            .ruleFor("adminCode", Admin::getAdminCode, rules -> rules.notBlank())
            .build();

        Admin admin = new Admin();
        assertEquals(Arrays.asList("name", "adminCode"), paths(inheriting.validate(admin)));
        assertEquals(Collections.singletonList("adminCode"), paths(independent.validate(admin)));
    }

    @Test void overridesOneInheritedFieldAndKeepsTheOtherParentRules() {
        Validator<User> parent = Validator.forType(User.class)
            .ruleFor("name", User::getName, rules -> rules.notBlank())
            .ruleFor("postalCode", User::getPostalCode, rules -> rules.notBlank())
            .build();
        Validator<User> ohio = Validator.forType(User.class)
            .include(parent)
            .overrideRuleFor("postalCode", User::getPostalCode,
                rules -> rules.matchesWhenPresent("\\d{5}", "Ohio ZIP must be 5 digits"))
            .build();

        User user = new User(); user.name = "Sam"; user.postalCode = "";
        assertTrue(ohio.validate(user).isValid());
        user.postalCode = "bad";
        assertEquals(Collections.singletonList("postalCode"), paths(ohio.validate(user)));
        user.postalCode = ""; user.name = "";
        assertEquals(Collections.singletonList("name"), paths(ohio.validate(user)));
    }

    @Test void selectsNamedRuleSetsFromThePayloadProductType() {
        Validator<ProductPayload> commonIdentity = Validator.forType(ProductPayload.class)
            .ruleFor("name", ProductPayload::getName, rules -> rules.notBlank())
            .ruleFor("sku", ProductPayload::getSku, rules -> rules.notBlank())
            .build();
        Validator<ProductPayload> commonPricing = Validator.forType(ProductPayload.class)
            .ruleFor("priceCents", ProductPayload::getPriceCents,
                rules -> rules.must(price -> price >= 0, "Price cannot be negative"))
            .build();
        Validator<ProductPayload> physical = Validator.forType(ProductPayload.class)
            .include(commonIdentity)
            .include(commonPricing)
            .overrideRuleFor("sku", ProductPayload::getSku,
                rules -> rules.notBlank().dependent(d -> d.matches("[A-Z]{3}-\\d{4}", "Physical SKU format is invalid")))
            .ruleFor("weight", ProductPayload::getWeight, rules -> rules.must(weight -> weight > 0, "Weight must be positive"))
            .build();
        Validator<ProductPayload> digital = Validator.forType(ProductPayload.class)
            .include(commonIdentity)
            .include(commonPricing)
            .overrideRuleFor("sku", ProductPayload::getSku,
                rules -> rules.notBlank().dependent(d -> d.matches("DIG-\\d{6}", "Digital SKU format is invalid")))
            .ruleFor("downloadUrl", ProductPayload::getDownloadUrl, rules -> rules.notBlank())
            .build();
        Validator<ProductPayload> allProducts = Validator.forType(ProductPayload.class)
            .whenCase(ProductPayload::getProductType, types -> types
                .on("PHYSICAL", rules -> rules.include(physical))
                .on("DIGITAL", rules -> rules.include(digital))
                .otherwise(rules -> rules.include(commonIdentity).include(commonPricing)))
            .build();

        ProductPayload payload = new ProductPayload(); payload.productType = "PHYSICAL";
        payload.name = "Chair"; payload.sku = "ABC-1234"; payload.weight = 4; payload.priceCents = 2000;
        assertTrue(allProducts.validate(payload).isValid());
        payload.productType = "DIGITAL"; payload.sku = "DIG-123456"; payload.downloadUrl = "https://example.test/file";
        assertTrue(allProducts.validate(payload).isValid());
        payload.sku = "ABC-1234";
        assertEquals(Collections.singletonList("sku"), paths(allProducts.validate(payload)));
        payload.productType = "UNKNOWN"; payload.sku = "any nonblank SKU";
        assertTrue(allProducts.validate(payload).isValid());
        payload.priceCents = -1;
        assertEquals(Collections.singletonList("priceCents"), paths(allProducts.validate(payload)));
    }

    private static List<String> paths(ValidationResult result) {
        List<String> paths = new ArrayList<>();
        for (Violation violation : result.getViolations()) paths.add(violation.getPropertyPath());
        return paths;
    }
}
