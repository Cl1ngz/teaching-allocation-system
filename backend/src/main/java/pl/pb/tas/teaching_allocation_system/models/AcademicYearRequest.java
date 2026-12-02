package pl.pb.tas.teaching_allocation_system.models;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import pl.pb.tas.teaching_allocation_system.validation.ConsecutiveYears;
import pl.pb.tas.teaching_allocation_system.validation.DatePeriod;
import pl.pb.tas.teaching_allocation_system.validation.EndAfterStart;

/**
 * Request to create an academic year.
 *
 * @param label     label YYYY/YYYY with consecutive years
 * @param startDate first day of the academic year
 * @param endDate   last day of the academic year (after startDate)
 */
@EndAfterStart
@Schema(description = "Academic year to create.")
public record AcademicYearRequest(
        @NotNull
        @Pattern(regexp = "\\d{4}/\\d{4}", message = "must have the format YYYY/YYYY")
        @ConsecutiveYears
        @Schema(description = "Label in the format YYYY/YYYY with consecutive years.", example = "2026/2027") String label,
        @NotNull @Schema(example = "2026-10-01") LocalDate startDate,
        @NotNull @Schema(description = "Must be after startDate.", example = "2027-09-30") LocalDate endDate)
        implements DatePeriod {
}
