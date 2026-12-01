package pl.pb.tas.teaching_allocation_system.models;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import pl.pb.tas.teaching_allocation_system.models.enums.Term;
import pl.pb.tas.teaching_allocation_system.validation.DatePeriod;
import pl.pb.tas.teaching_allocation_system.validation.EndAfterStart;

/**
 * Request to add a semester to an academic year.
 *
 * @param term      WINTER or SUMMER
 * @param startDate first day of the semester
 * @param endDate   last day of the semester (after startDate)
 */
@EndAfterStart
@Schema(description = "Semester to add to an academic year.")
public record SemesterRequest(
        @NotNull @Schema(example = "WINTER") Term term,
        @NotNull @Schema(example = "2026-10-01") LocalDate startDate,
        @NotNull @Schema(description = "Must be after startDate.", example = "2027-02-14") LocalDate endDate)
        implements DatePeriod {
}
