package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import pl.pb.tas.teaching_allocation_system.models.enums.EmployeeGroup;
import pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType;

/**
 * Teaching load (pensum) rule returned by the API.
 */
@Schema(description = "Annual teaching load (pensum) rule for a full-time position.")
public record PensumRuleResponse(
        @Schema(example = "1") Long id,
        @Schema(example = "3") Long positionId,
        @Schema(example = "ADIUNKT") String positionCode,
        @Schema(example = "adiunkt") String positionName,
        @Schema(example = "RESEARCH_TEACHING") EmployeeGroup employeeGroup,
        @Schema(example = "PRIMARY") EmploymentType employmentType,
        @Schema(description = "Annual pensum in hours for a full-time employment (1.0 FTE).", example = "240.00") BigDecimal annualHours,
        @Schema(description = "First day the rule is in force (inclusive).", example = "2024-10-01") LocalDate validFrom,
        @Schema(description = "Last day the rule is in force (inclusive); null means currently open.",
                example = "2026-09-30", nullable = true) LocalDate validTo) {
}
