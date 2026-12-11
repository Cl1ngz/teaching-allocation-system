package pl.pb.tas.teaching_allocation_system.models;

import java.util.List;

/**
 * Response of GET and PUT /api/v1/study-programs/{id}/courses: the course plan
 * together with the study program version, which the client sends back when
 * updating the plan (optimistic locking).
 */
public record StudyProgramCoursesResponse(
		long version,
		List<StudyProgramCourseItem> courses) {
}
