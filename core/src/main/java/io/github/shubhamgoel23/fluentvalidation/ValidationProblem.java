package io.github.shubhamgoel23.fluentvalidation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Framework-neutral validation error document. Its fields map to RFC 9457
 * Problem Details, with {@code errors} as the validation-specific extension.
 */
public final class ValidationProblem {
    public static final String DEFAULT_TYPE = "urn:fluentvalidation:validation-error";
    public static final String DEFAULT_TITLE = "Validation failed";
    public static final String DEFAULT_DETAIL = "One or more fields are invalid.";

    private final String type;
    private final String title;
    private final int status;
    private final String detail;
    private final String instance;
    private final List<Error> errors;

    public ValidationProblem(String type, String title, int status, String detail, String instance, List<Error> errors) {
        this.type = Objects.requireNonNull(type, "type");
        this.title = Objects.requireNonNull(title, "title");
        if (status < 100 || status > 599) throw new IllegalArgumentException("status must be an HTTP status code");
        this.status = status;
        this.detail = Objects.requireNonNull(detail, "detail");
        this.instance = instance;
        this.errors = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(errors, "errors")));
    }

    public static ValidationProblem from(ValidationResult result) {
        Objects.requireNonNull(result, "result");
        if (result.isValid()) throw new IllegalArgumentException("Cannot create a validation problem from a valid result");
        List<Error> errors = new ArrayList<>();
        for (Violation violation : result.getViolations()) {
            errors.add(new Error(violation.getPropertyPath(), violation.getCode(), violation.getMessage()));
        }
        return new ValidationProblem(DEFAULT_TYPE, DEFAULT_TITLE, 400, DEFAULT_DETAIL, null, errors);
    }

    public String getType() { return type; }
    public String getTitle() { return title; }
    public int getStatus() { return status; }
    public String getDetail() { return detail; }
    public String getInstance() { return instance; }
    public List<Error> getErrors() { return errors; }

    /** One invalid field or object-level constraint. Never includes the rejected payload value. */
    public static final class Error {
        private final String path;
        private final String code;
        private final String message;

        public Error(String path, String code, String message) {
            this.path = path == null ? "" : path;
            this.code = Objects.requireNonNull(code, "code");
            this.message = Objects.requireNonNull(message, "message");
        }
        public String getPath() { return path; }
        public String getCode() { return code; }
        public String getMessage() { return message; }
    }
}
