package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;

/**
 * One course of a study program's plan: the semester it is planned in and
 * whether it is mandatory.
 */
public record StudyProgramCourseItem(
		Long courseId,
		String code,
		String name,
		BigDecimal ects,
		Short semesterNo,
		boolean mandatory) {
}
