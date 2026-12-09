package io.github.shubhamgoel23.fluentvalidation.spring;

import io.github.shubhamgoel23.fluentvalidation.Validator;
import io.github.shubhamgoel23.fluentvalidation.ValidationProblem;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.ProblemDetail;
import org.springframework.validation.BeanPropertyBindingResult;
import static org.junit.jupiter.api.Assertions.*;

class FluentValidatorAdapterTest {
    public static final class Address {
        private final String city;
        Address(String city) { this.city = city; }
        public String getCity() { return city; }
    }
    public static final class Request {
        private final Address address;
        private final String name;
        Request(Address address, String name) { this.address = address; this.name = name; }
        public Address getAddress() { return address; }
        public String getName() { return name; }
    }

    @Test void mapsNestedViolationsToSpringFieldErrors() {
        Validator<Address> address = Validator.forType(Address.class)
            .ruleFor("city", Address::getCity, rules -> rules.notBlank("City is required"))
            .build();
        Validator<Request> core = Validator.forType(Request.class)
            .ruleFor("name", Request::getName, rules -> rules.notBlank("Name is required"))
            .nested("address", Request::getAddress, address)
            .build();
        FluentValidatorAdapter<Request> adapter = new FluentValidatorAdapter<>(core);
        Request request = new Request(new Address(" "), "");
        BeanPropertyBindingResult errors = new BeanPropertyBindingResult(request, "request");

        assertTrue(adapter.supports(Request.class));
        assertFalse(adapter.supports(Address.class));
        adapter.validate(request, errors);

        assertEquals(Arrays.asList("name", "address.city"), Arrays.asList(
            errors.getFieldErrors().get(0).getField(), errors.getFieldErrors().get(1).getField()));
        assertEquals("Name is required", errors.getFieldError("name").getDefaultMessage());

        ProblemDetail problem = FluentValidationProblemDetails.from(errors);
        assertEquals(400, problem.getStatus());
        assertEquals("urn:fluentvalidation:validation-error", problem.getType().toString());
        List<?> problemErrors = (List<?>) problem.getProperties().get("errors");
        assertEquals(2, problemErrors.size());
        ValidationProblem.Error first = (ValidationProblem.Error) problemErrors.get(0);
        assertEquals("name", first.getPath());
        assertEquals("NotBlank", first.getCode());
        assertEquals("Name is required", first.getMessage());
    }

    @Test void mapsCoreProblemToSpringProblemDetail() {
        Validator<Request> core = Validator.forType(Request.class)
            .ruleFor("name", Request::getName, rules -> rules.notBlank("Name is required"))
            .build();
        ProblemDetail problem = FluentValidationProblemDetails.from(core.validate(new Request(null, "")));
        assertEquals("Validation failed", problem.getTitle());
        assertEquals("One or more fields are invalid.", problem.getDetail());
        assertEquals(1, ((List<?>) problem.getProperties().get("errors")).size());
    }
}
