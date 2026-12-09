package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;

/**
 * Public API representation of one course on the paginated list.
 */
public record CourseListItem(
		Long id,
		String code,
		String name,
		String nameEn,
		BigDecimal ects,
		Long unitId,
		String unitName,
		boolean active) {
}
