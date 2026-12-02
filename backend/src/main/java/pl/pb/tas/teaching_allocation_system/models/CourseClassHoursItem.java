package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;

/**
 * One row of the planned hours of a course: the class type and the number
 * of hours planned for it.
 */
public record CourseClassHoursItem(
		Long classTypeId,
		String classTypeCode,
		String classTypeName,
		BigDecimal hours) {
}
