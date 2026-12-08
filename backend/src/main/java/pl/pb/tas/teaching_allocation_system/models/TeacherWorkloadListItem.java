package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;
import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

/** One teacher on the workload list of an academic year (SF-44). */
@Schema(description = "Teacher with the workload sums and statuses of both variants.")
public record TeacherWorkloadListItem(
		@Schema(example = "7") Long teacherId,
		@Schema(example = "Jan") String firstName,
		@Schema(example = "Kowalski") String lastName,
		boolean active,
		@Schema(example = "3", nullable = true) Long unitId,
		@Schema(example = "Katedra Oprogramowania", nullable = true) String unitName,
		@Schema(example = "240.00", nullable = true) BigDecimal effectivePensumHours,
		@Schema(nullable = true) Instant pensumCalculatedAt,
		WorkloadSummary approved,
		WorkloadSummary planned) {
}
