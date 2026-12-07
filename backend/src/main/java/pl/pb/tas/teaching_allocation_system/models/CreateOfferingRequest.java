package pl.pb.tas.teaching_allocation_system.models;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Body of POST /api/v1/semesters/{semesterId}/offerings. The offering starts
 * in the PLANNED status; it is the only course-semester pair allowed.
 */
public record CreateOfferingRequest(
		@NotNull @Positive
		@Schema(description = "Course to offer in the semester.", example = "7")
		Long courseId) {
}
