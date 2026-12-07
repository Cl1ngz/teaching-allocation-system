package pl.pb.tas.teaching_allocation_system.models;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Result of recalculating the pensum of all active teachers in an academic year (SF-40).
 */
@Schema(description = "Number of recalculated teachers and warnings collected during the recalculation.")
public record PensumRecalculationResult(
		@Schema(example = "3") Long academicYearId,
		@Schema(example = "2026/2027") String academicYearLabel,
		@Schema(description = "Teachers whose snapshot was written.", example = "14") int recalculatedCount,
		List<PensumWarning> warnings) {
}
