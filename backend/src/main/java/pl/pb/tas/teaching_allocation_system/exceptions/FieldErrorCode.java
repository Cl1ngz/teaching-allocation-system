package pl.pb.tas.teaching_allocation_system.exceptions;

/**
 * Catalog of the codes the API returns in {@link ApiFieldError#code()} (SF-30). The frontend
 * translates field errors by these codes, so every possible code is listed here and shown in
 * Swagger UI on the ApiFieldError schema (see {@code OpenApiConfig}).
 *
 * <p>Bean Validation codes are the simple names of the constraint annotations. The other codes
 * come from the services ({@link ApplicationException#invalidField}). A new code must be added here.
 */
public enum FieldErrorCode {

    // Bean Validation constraints on request bodies and query parameters.
    NOT_NULL("NotNull", "Value is required (missing or null)."),
    NOT_BLANK("NotBlank", "Text is required and cannot be empty or only whitespace."),
    SIZE("Size", "Text is too long (or a list has a wrong number of items)."),
    MIN("Min", "Whole number is below the minimum."),
    MAX("Max", "Whole number is above the maximum."),
    POSITIVE("Positive", "Number must be greater than 0."),
    POSITIVE_OR_ZERO("PositiveOrZero", "Number must be 0 or greater."),
    DECIMAL_MIN("DecimalMin", "Decimal number is below the minimum."),
    DECIMAL_MAX("DecimalMax", "Decimal number is above the maximum."),
    DIGITS("Digits", "Number has too many digits before or after the decimal point."),
    EMAIL("Email", "Not a valid e-mail address."),
    PATTERN("Pattern", "Text does not have the required format (academic year label: `YYYY/YYYY`)."),

    // Custom constraints (validation package).
    CONSECUTIVE_YEARS("ConsecutiveYears", "Academic year label must name two consecutive years, e.g. `2026/2027`."),
    END_AFTER_START("EndAfterStart", "`endDate` must be after `startDate`."),

    // Checks in the services.
    EXISTS("Exists", "No record with this id (an id sent in the request body)."),
    ACTIVE_UNIT("ActiveUnit", "The organizational unit is inactive."),
    ACTIVE_COURSE("ActiveCourse", "The course is inactive."),
    INVALID_PARENT_TYPE("InvalidParentType",
            "Wrong parent unit type: a faculty has no parent, a department needs a faculty, a division needs a department."),
    VALID_PERIOD("ValidPeriod", "`validTo` is before `validFrom`."),
    UNIQUE_CLASS_TYPE("UniqueClassType", "The same class type is listed more than once in `classHours`."),
    UNIQUE_COURSE("UniqueCourse", "The same course is listed more than once in `courses`."),
    UNIQUE_SPECIALIZATION("UniqueSpecialization", "The same specialization is listed more than once."),
    COURSE_CLASS_TYPE("CourseClassType", "The course has no planned hours for this class type."),
    GROUP_CODE_LENGTH("GroupCodeLength", "`codePrefix` plus the group number is longer than 30 characters."),
    ALLOWED_VALUES("AllowedValues", "Value is not one of the allowed values (`view`: `tree` or `flat`)."),
    SORT_VALID_COLUMN("SortValidColumn", "`sort` names a column the list cannot be sorted by."),
    RANGE("Range", "Number is outside the allowed range (`size`: 1 to 100).");

    private final String code;
    private final String description;

    FieldErrorCode(String code, String description) {
        this.code = code;
        this.description = description;
    }

    /** Value of {@code errors[].code} in the response. */
    public String code() {
        return code;
    }

    /** Short English description, shown in Swagger UI. */
    public String description() {
        return description;
    }
}
