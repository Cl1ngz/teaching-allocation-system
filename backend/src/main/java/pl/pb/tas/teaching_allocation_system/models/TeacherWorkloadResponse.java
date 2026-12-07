package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** Workload of one teacher in an academic year with the assignments it comes from (SF-44). */
@Schema(description = "Workload of a teacher in an academic year: sums, pensum, difference, status and assignments.")
public record TeacherWorkloadResponse(
		@Schema(example = "7") Long teacherId,
		@Schema(example = "Jan") String firstName,
		@Schema(example = "Kowalski") String lastName,
		boolean active,
		@Schema(description = "Unit of the current PRIMARY employment; null without one.", example = "3", nullable = true)
		Long unitId,
		@Schema(example = "Katedra Oprogramowania", nullable = true) String unitName,
		@Schema(example = "1") Long academicYearId,
		@Schema(example = "2026/2027") String academicYearLabel,
		@Schema(description = "Effective pensum from the snapshot (SF-40); null when not calculated.",
				example = "240.00", nullable = true) BigDecimal effectivePensumHours,
		@Schema(description = "When the pensum snapshot was calculated.", nullable = true) Instant pensumCalculatedAt,
		@Schema(description = "APPROVED assignments only.") WorkloadSummary approved,
		@Schema(description = "DRAFT and APPROVED assignments.") WorkloadSummary planned,
		List<WorkloadAssignmentItem> assignments) {
}
