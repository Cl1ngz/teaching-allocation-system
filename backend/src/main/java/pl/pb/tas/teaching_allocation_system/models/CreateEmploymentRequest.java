package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import pl.pb.tas.teaching_allocation_system.models.enums.EmployeeGroup;
import pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType;

/**
 * Body of POST /api/v1/teachers/{teacherId}/employments.
 */
@Schema(description = "Employment data to create for a teacher.")
public record CreateEmploymentRequest(
		@NotNull @Schema(example = "3") Long unitId,
		@NotNull @Schema(example = "4") Long positionId,
		@NotNull @Schema(example = "RESEARCH_TEACHING") EmployeeGroup employeeGroup,
		@NotNull @Schema(example = "PRIMARY") EmploymentType employmentType,
		@NotNull
		@DecimalMin(value = "0.00", inclusive = false, message = "must be greater than 0")
		@DecimalMax(value = "1.00", message = "must be less than or equal to 1")
		@Digits(integer = 1, fraction = 2)
		@Schema(description = "Full-time equivalent in range (0, 1].", example = "1.00")
		BigDecimal fte,
		@NotNull @Schema(example = "2026-10-01") LocalDate validFrom,
		@Schema(example = "null", nullable = true) LocalDate validTo) {
}
