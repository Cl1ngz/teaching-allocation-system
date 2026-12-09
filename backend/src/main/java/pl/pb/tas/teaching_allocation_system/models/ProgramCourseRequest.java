package pl.pb.tas.teaching_allocation_system.models;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * One course of the study plan submitted to
 * PUT /api/v1/study-programs/{id}/courses. A course appears at most once per
 * study program (checked in the service); the same course may belong to other
 * programs in a different semester.
 */
public record ProgramCourseRequest(
		@NotNull Long courseId,
		@NotNull @Min(1) @Max(12) Short semesterNo,
		@NotNull Boolean mandatory) {
}
