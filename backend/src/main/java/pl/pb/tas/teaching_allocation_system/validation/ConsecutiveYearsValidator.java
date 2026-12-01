package pl.pb.tas.teaching_allocation_system.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class ConsecutiveYearsValidator implements ConstraintValidator<ConsecutiveYears, String> {

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        // A missing or badly formatted label is reported by @NotNull and @Pattern.
        if (value == null || !value.matches("\\d{4}/\\d{4}")) {
            return true;
        }
        int first = Integer.parseInt(value.substring(0, 4));
        int second = Integer.parseInt(value.substring(5));
        return second == first + 1;
    }
}
