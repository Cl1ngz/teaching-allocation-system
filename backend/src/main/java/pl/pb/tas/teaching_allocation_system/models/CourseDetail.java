package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;
import java.util.List;

/**
 * Full API representation of a single course. Used by the details endpoint
 * and returned after create, update, activate and deactivate so the client
 * always has the current version for the next edit.
 *
 * <p>The version field enables optimistic locking: the client sends it back
 * in {@link UpdateCourseRequest}; a stale version is rejected with 409 CONFLICT.</p>
 */
public record CourseDetail(
		Long id,
		String code,
		String name,
		String nameEn,
		BigDecimal ects,
		String usosId,
		boolean active,
		long version,
		Long unitId,
		String unitName,
		Long minDegreeId,
		String minDegreeCode,
		String minDegreeName,
		List<CourseClassHoursItem> classHours) {
}
