package pl.pb.tas.teaching_allocation_system.models;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * Body of PUT /api/v1/study-programs/{id}/courses. The version is the current
 * version of the study program: replacing the course plan is treated as a
 * change of the program itself, so a stale version is rejected with
 * 409 CONFLICT and the plan replacement bumps the version.
 */
public record UpdateStudyProgramCoursesRequest(
		@NotNull Long version,
		@NotNull List<@NotNull @Valid ProgramCourseRequest> courses) {
}
