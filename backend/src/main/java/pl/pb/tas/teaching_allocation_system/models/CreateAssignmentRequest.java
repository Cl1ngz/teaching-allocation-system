package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

/**
 * Body of POST /api/v1/class-groups/{groupId}/assignments (SF-43).
 */
public record CreateAssignmentRequest(
		@NotNull
		@Schema(example = "7")
		Long teacherId,
		@NotNull @DecimalMin(value = "0", inclusive = false) @DecimalMax("100") @Digits(integer = 3, fraction = 2)
		@Schema(description = "Share of the group in percent, in (0; 100].", example = "50.00")
		BigDecimal sharePercent) {
}
