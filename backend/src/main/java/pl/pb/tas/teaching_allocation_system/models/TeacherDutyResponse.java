package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import pl.pb.tas.teaching_allocation_system.models.enums.DutyCategory;

/**
 * Public API representation of a teacher's additional duty in an academic year.
 */
@Schema(description = "Additional duty of a teacher with its pensum reduction.")
public record TeacherDutyResponse(
		@Schema(example = "10") Long id,
		@Schema(example = "7") Long teacherId,
		@Schema(example = "1") Long academicYearId,
		@Schema(example = "2026/2027") String academicYearLabel,
		@Schema(example = "1") Long dutyTypeId,
		@Schema(example = "DEAN") String dutyTypeCode,
		@Schema(example = "dziekan") String dutyTypeName,
		@Schema(example = "ADMINISTRATIVE") DutyCategory dutyCategory,
		@Schema(example = "120.00") BigDecimal reductionHours,
		@Schema(example = "Wydział Informatyki", nullable = true) String note) {
}
