package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

/**
 * Body of PATCH /api/v1/assignments/{id} (SF-43). version must match the
 * assignment's current version (optimistic locking), like the group update.
 */
public record UpdateAssignmentRequest(
		@NotNull @DecimalMin(value = "0", inclusive = false) @DecimalMax("100") @Digits(integer = 3, fraction = 2)
		@Schema(description = "New share of the group in percent, in (0; 100].", example = "30.00")
		BigDecimal sharePercent,
		@NotNull
		@Schema(description = "Version from the last read.", example = "0")
		Long version) {
}
