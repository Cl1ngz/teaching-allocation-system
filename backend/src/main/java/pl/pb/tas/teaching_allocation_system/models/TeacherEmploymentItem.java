package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;
import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import pl.pb.tas.teaching_allocation_system.models.enums.EmployeeGroup;
import pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType;

/**
 * One employment entry on the teacher details view.
 */
@Schema(description = "Employment record of a teacher with unit and position.")
public record TeacherEmploymentItem(
		@Schema(example = "10") Long id,
		@Schema(example = "3") Long unitId,
		@Schema(example = "Katedra Oprogramowania") String unitName,
		@Schema(example = "4") Long positionId,
		@Schema(example = "ADIUNKT") String positionCode,
		@Schema(example = "adiunkt") String positionName,
		@Schema(example = "RESEARCH_TEACHING") EmployeeGroup employeeGroup,
		@Schema(example = "PRIMARY") EmploymentType employmentType,
		@Schema(example = "1.00") BigDecimal fte,
		@Schema(example = "2020-10-01") LocalDate validFrom,
		@Schema(example = "null", nullable = true) LocalDate validTo,
		@Schema(description = "Whether this employment is currently in force.") boolean current) {
}
