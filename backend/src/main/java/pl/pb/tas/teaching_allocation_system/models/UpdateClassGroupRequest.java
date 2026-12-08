package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * Body of PUT /api/v1/class-groups/{id}. version must match the group's
 * current version (optimistic locking), like the course update.
 */
public record UpdateClassGroupRequest(
		@NotNull
		@Schema(description = "Version from the last read.",
				example = "2")
		Long version,
		@NotNull @Positive @Digits(integer = 4, fraction = 2)
		@Schema(example = "15.00")
		BigDecimal hours,
		@PositiveOrZero
		@Schema(description = "Students signed up; optional.", example = "24")
		Integer studentCount) {
}
