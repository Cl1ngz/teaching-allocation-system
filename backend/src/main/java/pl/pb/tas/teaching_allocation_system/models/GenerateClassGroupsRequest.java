package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /api/v1/offerings/{id}/groups/generate. Creates count groups
 * named codePrefix + 1 .. codePrefix + count. All-or-nothing: if any of the
 * codes already exists for the class type in the offering, nothing is created.
 */
public record GenerateClassGroupsRequest(
		@NotNull @Positive
		@Schema(description = "Class type of the groups.",
				example = "3")
		Long classTypeId,
		@Min(1) @Max(100)
		@Schema(description = "How many groups to create.", example = "4")
		int count,
		@NotBlank @Size(max = 30)
		@Schema(description = "Prefix of the group codes; group 1 becomes codePrefix + 1.", example = "L")
		String codePrefix,
		@Positive @Digits(integer = 4, fraction = 2)
		@Schema(description = "Hours of each group; defaults to the course's planned hours for the class type.",
				example = "30.00")
		BigDecimal hours,
		@PositiveOrZero
		@Schema(description = "Students signed up for each group; optional.", example = "24")
		Integer studentCount) {
}
