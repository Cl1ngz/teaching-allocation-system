package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import pl.pb.tas.teaching_allocation_system.models.enums.DutyCategory;

/**
 * Additional duty type from the dictionary.
 */
@Schema(description = "Duty type dictionary entry.")
public record DutyTypeResponse(
		@Schema(example = "1") Long id,
		@Schema(example = "DEAN") String code,
		@Schema(example = "dziekan") String name,
		@Schema(example = "ADMINISTRATIVE") DutyCategory category,
		@Schema(description = "Default yearly pensum reduction in hours; null means manual entry.",
				example = "120.00", nullable = true)
		BigDecimal defaultReductionHours) {
}
