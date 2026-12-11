package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of PUT /api/v1/teacher-duties/{id}.
 */
@Schema(description = "Additional duty data to update.")
public record UpdateTeacherDutyRequest(
		@NotNull @Schema(example = "1") Long academicYearId,
		@NotNull @Schema(example = "1") Long dutyTypeId,
		@DecimalMin(value = "0.00", message = "must be greater than or equal to 0")
		@Digits(integer = 4, fraction = 2)
		@Schema(description = "Pensum reduction in hours. Defaults to the duty type's defaultReductionHours when omitted.",
				example = "90.00", nullable = true)
		BigDecimal reductionHours,
		@Size(max = 2000) @Schema(example = "Kierownik projektu NCN", nullable = true) String note) {
}
