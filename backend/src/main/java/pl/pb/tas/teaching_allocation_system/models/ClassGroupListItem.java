package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Class group with its assignment cover. Allocation ignores assignments with
 * the CANCELLED status, only DRAFT and APPROVED shares are summed.
 */
public record ClassGroupListItem(
		@Schema(example = "11") long id,
		@Schema(example = "3") long offeringId,
		@Schema(example = "3") long classTypeId,
		@Schema(example = "LAB") String classTypeCode,
		@Schema(example = "L1") String groupCode,
		BigDecimal hours,
		@Schema(description = "Students signed up; null when unknown.") Integer studentCount,
		@Schema(description = "Summed DRAFT and APPROVED assignment shares as a percentage", example = "100.00")
		BigDecimal allocationPercent,
		@Schema(description = "Hours not covered by DRAFT and APPROVED assignments", example = "0.00")
		BigDecimal unallocatedHours,
		@Schema(description = "Optimistic locking version")
		long version) {
}
