package io.github.shubhamgoel23.fluentvalidation;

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
    static final class Applicant {
        private String firstName, email;
        String getFirstName() { return firstName; }
        String getEmail() { return email; }
    }
    static final class AddressPayload {
        private String street, postalCode;
        String getStreet() { return street; }
        String getPostalCode() { return postalCode; }
    }
    static final class Application {
        private String state, productType, downloadUrl, password, confirmPassword;
        private int weight;
        private AddressPayload address;
        private List<Applicant> applicants;
        String getState() { return state; }
        String getProductType() { return productType; }
        String getDownloadUrl() { return downloadUrl; }
        String getPassword() { return password; }
        String getConfirmPassword() { return confirmPassword; }
        int getWeight() { return weight; }
        AddressPayload getAddress() { return address; }
        List<Applicant> getApplicants() { return applicants; }
    }

    @Test void describesConfiguredRulesAndConditionalCases() {
        Validator<User> validator = Validator.forType(User.class)
            .ruleFor("name", User::getName, rules -> rules.notBlank("Name required"))
            .whenCase("state", User::getState, cases -> cases
                .on("OH", ohio -> ohio.ruleFor("postalCode", User::getPostalCode,
                    rules -> rules.matchesWhenPresent("\\d{5}", "Use 5 digits"))))
            .build();
        assertEquals(2, validator.describe().size());
        assertEquals("name", validator.describe().get(0).getPath());
        assertEquals("NotBlank", validator.describe().get(0).getRule());
        assertEquals("state = OH", validator.describe().get(1).getCondition());
        assertThrows(UnsupportedOperationException.class, () -> validator.describe().clear());
    }

    @Test void describesAndExecutesNestedCommonStateProductAndDependentRules() {
        Validator<AddressPayload> addressRules = Validator.forType(AddressPayload.class)
            .ruleFor("street", AddressPayload::getStreet, rules -> rules.notBlank().minLength(5))
            .build();
        Validator<Applicant> applicantRules = Validator.forType(Applicant.class)
            .ruleFor("firstName", Applicant::getFirstName, rules -> rules.notBlank())
            .ruleFor("email", Applicant::getEmail, rules -> rules.notBlank().email())
            .build();
        Validator<Application> common = Validator.forType(Application.class)
            .nested("address", Application::getAddress, addressRules)
            .forEach("applicants", Application::getApplicants, applicantRules)
            .ruleFor("confirmPassword", Application::getConfirmPassword, rules -> rules.notBlank()
                .dependent(dependent -> dependent.must("PasswordsMatch",
                    (confirm, app) -> Objects.equals(confirm, app.getPassword()), "Passwords must match")))
            .build();

        Validator<Application> validator = Validator.forType(Application.class)
            .include(common)
            .whenCase("state", Application::getState, cases -> cases
                .on("OH", ohio -> ohio.ruleFor("address.postalCode", app -> app.getAddress() == null ? null : app.getAddress().getPostalCode(),
                    rules -> rules.matchesWhenPresent("\\d{5}", "Ohio ZIP must be 5 digits")))
                .on("WI", wisconsin -> wisconsin.must("applicants[1]", "SecondaryApplicantRequired",
                    app -> app.getApplicants() != null && app.getApplicants().size() > 1 && app.getApplicants().get(1) != null,
                    "Wisconsin requires a secondary applicant")))
            .whenCase("productType", Application::getProductType, cases -> cases
                .on("PHYSICAL", physical -> physical.ruleFor("weight", Application::getWeight,
                    rules -> rules.must(weight -> weight > 0, "Physical products need a positive weight")))
                .on("DIGITAL", digital -> digital.ruleFor("downloadUrl", Application::getDownloadUrl,
                    rules -> rules.notBlank("Digital products need a download URL"))))
            .build();

        Map<String, RuleDescription> byPath = new LinkedHashMap<>();
        for (RuleDescription description : validator.describe()) {
            String key = description.getPath() + "|" + description.getCondition();
            byPath.put(key, description);
        }
        RuleDescription nested = byPath.get("address.street|null");
        assertNotNull(nested);
        assertEquals("Size", byPath.get("address.street|null").getRule());
        assertEquals(5, byPath.get("address.street|null").getParameters().get("minimum"));
        RuleDescription item = byPath.get("applicants[].email|null");
        assertNotNull(item);
        RuleDescription ohioZip = byPath.get("address.postalCode|state = OH");
        assertNotNull(ohioZip);
        assertEquals("\\d{5}", ohioZip.getParameters().get("regex"));
        assertNotNull(byPath.get("applicants[1]|state = WI"));
        assertNotNull(byPath.get("downloadUrl|productType = DIGITAL"));
        assertEquals("when previous rules pass", byPath.get("confirmPassword|when previous rules pass").getCondition());

        Application ohioDigital = new Application();
        ohioDigital.state = "OH";
        ohioDigital.productType = "DIGITAL";
        ohioDigital.downloadUrl = "";
        ohioDigital.address = new AddressPayload();
        ohioDigital.address.street = "Broadway";
        ohioDigital.address.postalCode = ""; // Optional in Ohio; format applies only when supplied.
        ohioDigital.applicants = Collections.singletonList(validApplicant());
        ohioDigital.password = "secret";
        ohioDigital.confirmPassword = "secret";
        assertEquals(Collections.singletonList("downloadUrl"), paths(validator.validate(ohioDigital)));

        ohioDigital.state = "WI";
        ohioDigital.productType = "PHYSICAL";
        ohioDigital.weight = 10;
        ValidationResult wisconsin = validator.validate(ohioDigital);
        assertTrue(paths(wisconsin).contains("applicants[1]"));
        assertFalse(paths(wisconsin).contains("downloadUrl"));
    }

    private static Applicant validApplicant() {
        Applicant applicant = new Applicant();
        applicant.firstName = "Ada";
        applicant.email = "ada@example.test";
        return applicant;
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

    @Test void exposesOneFrameworkNeutralProblemShapeAndThrowShortcut() {
        Validator<User> validator = Validator.forType(User.class)
            .ruleFor("email", User::getEmail, rules -> rules.notBlank("Email is required"))
            .build();
        User user = new User();
        ValidationResult result = validator.validate(user);
        ValidationProblem problem = result.toProblem();

        assertEquals(400, problem.getStatus());
        assertEquals(ValidationProblem.DEFAULT_TYPE, problem.getType());
        assertEquals(1, problem.getErrors().size());
        assertEquals("email", problem.getErrors().get(0).getPath());
        assertEquals("NotBlank", problem.getErrors().get(0).getCode());
        assertEquals("Email is required", problem.getErrors().get(0).getMessage());
        assertThrows(UnsupportedOperationException.class, () -> problem.getErrors().clear());
        assertThrows(ValidationException.class, result::orThrow);
        User validUser = new User();
        validUser.email = "ok@example.test";
        assertTrue(validator.validate(validUser).orThrow().isValid());
        assertThrows(IllegalArgumentException.class, () -> validator.validate(validUser).toProblem());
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
