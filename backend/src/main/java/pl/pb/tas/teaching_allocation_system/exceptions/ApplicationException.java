package pl.pb.tas.teaching_allocation_system.exceptions;

import java.util.List;

/**
 * Application exception carrying an {@link ErrorCode}. Services throw it to signal
 * business errors, e.g. {@code throw new ApplicationException(ErrorCode.NOT_FOUND, "Teacher not found.")}.
 * The message is returned to the client, so it must never contain internal details.
 */
public class ApplicationException extends RuntimeException {
    private final ErrorCode errorCode;
    private final List<ApiFieldError> fieldErrors;

    public ApplicationException(ErrorCode errorCode) {
        this(errorCode, errorCode.getDefaultMessage(), List.of());
    }
    public ApplicationException(ErrorCode errorCode, String message) {
        this(errorCode, message, List.of());
    }
    public ApplicationException(ErrorCode errorCode, String message, List<ApiFieldError> fieldErrors) {
        super(message);
        this.errorCode = errorCode;
        this.fieldErrors = List.copyOf(fieldErrors);
    }

    /** 400 VALIDATION_ERROR for a single bad field. */
    public static ApplicationException invalidField(String field, String code, String message) {
        return new ApplicationException(ErrorCode.VALIDATION_ERROR, message,
                List.of(new ApiFieldError(field, code, message)));
    }

    // Common errors (SF-55). The resource is named in lower case, e.g. "course" or "study program";
    // messages do not contain ids or other identifiers of the resource.

    /** 404 NOT_FOUND for the resource in the URL, e.g. "Course not found.". */
    public static ApplicationException notFound(String resource) {
        return new ApplicationException(ErrorCode.NOT_FOUND, capitalize(resource) + " not found.");
    }

    /** 409 CONFLICT with the given message. */
    public static ApplicationException conflict(String message) {
        return new ApplicationException(ErrorCode.CONFLICT, message);
    }

    /** 409 CONFLICT when the version sent by the client is not the current one. */
    public static ApplicationException staleVersion(String resource) {
        return conflict("The " + resource + " was changed by someone else. Reload it and try again.");
    }

    /** 409 CONFLICT when a unique value is taken, e.g. "Course with this code already exists.". */
    public static ApplicationException alreadyExists(String resource, String field) {
        return conflict(capitalize(resource) + " with this " + field + " already exists.");
    }

    /** 409 CONFLICT when the resource is already in the requested state, e.g. "Course is already active.". */
    public static ApplicationException alreadyInState(String resource, Object state) {
        return conflict(capitalize(resource) + " is already " + state + ".");
    }

    private static String capitalize(String text) {
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }
    public ErrorCode getErrorCode() {
        return errorCode;
    }
    public List<ApiFieldError> getFieldErrors() {
        return fieldErrors;
    }
}
