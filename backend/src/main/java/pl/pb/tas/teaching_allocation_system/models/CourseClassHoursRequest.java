package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Planned hours for a course's class type.
 * This may only be specified once per classTypeId.
 */
public record CourseClassHoursRequest(
		@NotNull Long classTypeId,
		@NotNull @Positive @Digits(integer = 4, fraction = 2) BigDecimal hours) {
}
