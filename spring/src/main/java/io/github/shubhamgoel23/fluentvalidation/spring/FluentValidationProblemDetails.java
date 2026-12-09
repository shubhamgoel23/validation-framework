package io.github.shubhamgoel23.fluentvalidation.spring;

import io.github.shubhamgoel23.fluentvalidation.ValidationProblem;
import io.github.shubhamgoel23.fluentvalidation.ValidationResult;
import io.github.shubhamgoel23.fluentvalidation.Violation;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.validation.Errors;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;

/** Maps library and Spring validation failures to Spring's RFC 9457 ProblemDetail. */
public final class FluentValidationProblemDetails {
    private FluentValidationProblemDetails() { }

    public static ProblemDetail from(ValidationResult result) {
        return from(result.toProblem());
    }

    public static ProblemDetail from(ValidationProblem problem) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(
            HttpStatusCode.valueOf(problem.getStatus()), problem.getDetail());
        detail.setType(URI.create(problem.getType()));
        detail.setTitle(problem.getTitle());
        if (problem.getInstance() != null) detail.setInstance(URI.create(problem.getInstance()));
        detail.setProperty("errors", problem.getErrors());
        return detail;
    }

    /** Map BindingResult field and object errors to the same {@code errors} extension. */
    public static ProblemDetail from(Errors springErrors) {
        List<ValidationProblem.Error> errors = new ArrayList<>();
        for (ObjectError error : springErrors.getAllErrors()) {
            String path = error instanceof FieldError fieldError ? fieldError.getField() : "";
            String code = error.getCode() == null ? "Validation" : error.getCode();
            String message = error.getDefaultMessage() == null ? "Validation failed" : error.getDefaultMessage();
            errors.add(new ValidationProblem.Error(path, code, message));
        }
        return from(new ValidationProblem(ValidationProblem.DEFAULT_TYPE,
            ValidationProblem.DEFAULT_TITLE, 400, ValidationProblem.DEFAULT_DETAIL, null, errors));
    }
}
