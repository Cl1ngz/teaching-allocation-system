package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import pl.pb.tas.teaching_allocation_system.models.enums.EmployeeGroup;
import pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType;

/**
 * Request to create a new pensum rule.
 */
@Schema(description = "Pensum rule to create.")
public record CreatePensumRuleRequest(
        @NotNull @Schema(description = "Position identifier from /api/v1/dictionaries/positions.", example = "3") Long positionId,
        @NotNull @Schema(example = "RESEARCH_TEACHING") EmployeeGroup employeeGroup,
        @NotNull @Schema(example = "PRIMARY") EmploymentType employmentType,
        @NotNull
        @DecimalMin(value = "0.00", message = "must be greater than or equal to 0")
        @Digits(integer = 4, fraction = 2)
        @Schema(description = "Annual hours (>= 0).", example = "240.00") BigDecimal annualHours,
        @NotNull @Schema(description = "First day the rule is in force (inclusive).", example = "2026-10-01") LocalDate validFrom,
        @Schema(description = "Optional last day the rule is in force (inclusive, must be >= validFrom).",
                example = "2027-09-30", nullable = true) LocalDate validTo) {
}
