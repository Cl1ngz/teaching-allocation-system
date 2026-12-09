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
    public ErrorCode getErrorCode() {
        return errorCode;
    }
    public List<ApiFieldError> getFieldErrors() {
        return fieldErrors;
    }
}
