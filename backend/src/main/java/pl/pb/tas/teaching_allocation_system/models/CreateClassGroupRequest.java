package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /api/v1/offerings/{id}/groups. hours defaults to the course's
 * planned hours for the class type (course_class_hours) when absent; the class
 * type must be one of the course's, otherwise the request is rejected.
 * studentCount is optional.
 */
public record CreateClassGroupRequest(
		@NotNull @Positive
		@Schema(description = "Class type of the group.",
				example = "3")
		Long classTypeId,
		@NotBlank @Size(max = 30)
		@Schema(description = "Group code, unique within the offering and class type.", example = "L1")
		String groupCode,
		@Positive @Digits(integer = 4, fraction = 2)
		@Schema(description = "Hours of the group; defaults to the course's planned hours for the class type.",
				example = "30.00")
		BigDecimal hours,
		@PositiveOrZero
		@Schema(description = "Students signed up; optional.", example = "24")
		Integer studentCount) {
}
