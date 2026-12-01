package pl.pb.tas.teaching_allocation_system.validation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

/** An academic year label YYYY/YYYY whose second year is the first plus one (2026/2027, not 2026/2028). */
@Documented
@Constraint(validatedBy = ConsecutiveYearsValidator.class)
@Target({ ElementType.METHOD, ElementType.FIELD, ElementType.ANNOTATION_TYPE,
        ElementType.CONSTRUCTOR, ElementType.PARAMETER, ElementType.TYPE_USE })
@Retention(RetentionPolicy.RUNTIME)
public @interface ConsecutiveYears {

    String message() default "must consist of two consecutive years, e.g. 2026/2027";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
