package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Yearly pensum snapshot of a teacher with the breakdown by employment (SF-40).
 */
@Schema(description = "Saved pensum of a teacher in an academic year with the current breakdown by employment.")
public record TeacherPensumResponse(
		@Schema(example = "7") Long teacherId,
		@Schema(example = "3") Long academicYearId,
		@Schema(example = "2026/2027") String academicYearLabel,
		@Schema(description = "Sum of the employment contributions.", example = "240.00") BigDecimal baseHours,
		@Schema(description = "Sum of duty reductions, at most baseHours.", example = "30.00") BigDecimal reductionHours,
		@Schema(description = "baseHours - reductionHours, computed by the database.", example = "210.00")
		BigDecimal effectiveHours,
		@Schema(example = "2026-12-07T17:00:00Z") Instant calculatedAt,
		@Schema(description = "True when employments, rules or duties changed after the calculation; "
				+ "the breakdown then shows the current data and the pensum should be recalculated.")
		boolean stale,
		List<PensumEmploymentItem> employments,
		List<PensumWarning> warnings) {
}
