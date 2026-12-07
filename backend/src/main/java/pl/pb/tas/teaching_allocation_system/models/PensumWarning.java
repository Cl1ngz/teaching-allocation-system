package pl.pb.tas.teaching_allocation_system.models;

import io.swagger.v3.oas.annotations.media.Schema;
import pl.pb.tas.teaching_allocation_system.models.enums.PensumWarningType;

/**
 * Warning returned instead of an error when the pensum calculation can go on (SF-40).
 */
@Schema(description = "Warning from the pensum calculation. The calculation went on; the message says what was skipped or cut.")
public record PensumWarning(
		@Schema(example = "7") Long teacherId,
		@Schema(description = "Employment the warning is about; null when it concerns the whole teacher.",
				example = "12", nullable = true) Long employmentId,
		@Schema(example = "NO_PENSUM_RULE") PensumWarningType type,
		@Schema(example = "No pensum rule for position ADIUNKT, group TEACHING, employment SECONDARY on 2026-10-01; employment skipped.")
		String message) {
}
