package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import pl.pb.tas.teaching_allocation_system.models.enums.WorkloadStatus;

/** Workload of one variant (APPROVED or PLANNED) compared with the pensum (SF-44). */
@Schema(description = "Workload of one variant. The status compares weighted yearly hours with the effective pensum.")
public record WorkloadSummary(
		@Schema(description = "Group hours x share / 100.") WorkloadHours hours,
		@Schema(description = "Hours x class type weight; these are compared with the pensum.") WorkloadHours weightedHours,
		@Schema(description = "Weighted yearly hours - effective pensum; negative = below the pensum, "
				+ "null without a pensum snapshot.", example = "-15.00", nullable = true) BigDecimal difference,
		@Schema(example = "UNDER") WorkloadStatus status) {
}
