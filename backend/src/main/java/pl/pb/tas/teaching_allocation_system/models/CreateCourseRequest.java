package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /api/v1/courses. The 'active' flag is not part of the payload:
 * a new course is always active and only the activate/deactivate endpoints
 * change that flag.
 */
public record CreateCourseRequest(
		@NotNull Long unitId,
		@NotBlank @Size(max = 50) String code,
		@NotBlank @Size(max = 255) String name,
		@Size(max = 255) String nameEn,
		@NotNull @DecimalMin("0.0") @Digits(integer = 3, fraction = 1) BigDecimal ects,
		@Size(max = 50) String usosId,
		Long minDegreeId,
		@NotNull List<@NotNull @Valid CourseClassHoursRequest> classHours) {
}
