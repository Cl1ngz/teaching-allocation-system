package pl.pb.tas.teaching_allocation_system.models;

import pl.pb.tas.teaching_allocation_system.models.enums.StudyLevel;

/**
 * Full API representation of a single study program. Used by the details
 * endpoint and returned after create, update, activate and deactivate so the
 * client always has the current version for the next edit.
 *
 * <p>The version field enables optimistic locking: the client sends it back
 * in {@link UpdateStudyProgramRequest} and in
 * {@link UpdateStudyProgramCoursesRequest}; a stale version is rejected with
 * 409 CONFLICT.</p>
 */
public record StudyProgramDetail(
		Long id,
		String code,
		String name,
		StudyLevel level,
		String usosId,
		boolean active,
		long version,
		Long unitId,
		String unitName) {
}
