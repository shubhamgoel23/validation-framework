package io.github.shubhamgoel23.fluentvalidation;

/** One validation failure with a machine-readable code and property path. */
public final class Violation {
    private final String propertyPath;
    private final String code;
    private final String message;

    public Violation(String propertyPath, String code, String message) {
        this.propertyPath = propertyPath == null ? "" : propertyPath;
        this.code = code;
        this.message = message;
    }

    public String getPropertyPath() { return propertyPath; }
    public String getCode() { return code; }
    public String getMessage() { return message; }

    @Override public String toString() {
        return propertyPath.isEmpty() ? message : propertyPath + ": " + message;
    }
}
