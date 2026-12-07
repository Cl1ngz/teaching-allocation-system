package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import pl.pb.tas.teaching_allocation_system.models.enums.EmployeeGroup;
import pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType;

/**
 * Share of one employment in the yearly pensum of a teacher (SF-40).
 */
@Schema(description = "Contribution of one employment to the base pensum: annualHours x fte x periodShare.")
public record PensumEmploymentItem(
		@Schema(example = "12") Long employmentId,
		@Schema(example = "ADIUNKT") String positionCode,
		@Schema(example = "adiunkt") String positionName,
		@Schema(example = "RESEARCH_TEACHING") EmployeeGroup employeeGroup,
		@Schema(example = "PRIMARY") EmploymentType employmentType,
		@Schema(example = "1.00") BigDecimal fte,
		@Schema(description = "First day of the employment counted in this academic year.", example = "2026-10-01")
		LocalDate countedFrom,
		@Schema(description = "Last day of the employment counted in this academic year.", example = "2027-09-30")
		LocalDate countedTo,
		@Schema(description = "Annual hours from the pensum rule for a full-time employment; null when no rule was found.",
				example = "240.00", nullable = true) BigDecimal ruleAnnualHours,
		@Schema(description = "Days of the employment in the year divided by the days of the year.", example = "1.0000")
		BigDecimal periodShare,
		@Schema(description = "Hours added to the base pensum (rounded to 0.01); null when no rule was found.",
				example = "240.00", nullable = true) BigDecimal hours) {
}
