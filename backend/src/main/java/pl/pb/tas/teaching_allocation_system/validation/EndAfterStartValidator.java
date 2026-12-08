package pl.pb.tas.teaching_allocation_system.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class EndAfterStartValidator implements ConstraintValidator<EndAfterStart, DatePeriod> {

    @Override
    public boolean isValid(DatePeriod value, ConstraintValidatorContext context) {
        // Missing dates are reported by @NotNull.
        if (value == null || value.startDate() == null || value.endDate() == null
                || value.endDate().isAfter(value.startDate())) {
            return true;
        }
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                .addPropertyNode("endDate")
                .addConstraintViolation();
        return false;
    }
}
