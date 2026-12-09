package pl.pb.tas.teaching_allocation_system.models;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * One item in PUT /api/v1/teachers/{teacherId}/specializations.
 */
@Schema(description = "Teacher specialization assignment with optional competence level (1-3).")
public record TeacherSpecializationRequest(
		@NotNull @Schema(example = "1") Long specializationId,
		@Min(1) @Max(3) @Schema(description = "Competence level from 1 to 3.", example = "3", nullable = true)
		Short level) {
}
