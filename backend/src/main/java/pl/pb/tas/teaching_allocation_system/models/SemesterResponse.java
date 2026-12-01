package pl.pb.tas.teaching_allocation_system.models;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import pl.pb.tas.teaching_allocation_system.models.enums.Term;

@Schema(description = "Semester of an academic year.")
public record SemesterResponse(
        @Schema(example = "1") Long id,
        @Schema(example = "WINTER") Term term,
        @Schema(example = "2026-10-01") LocalDate startDate,
        @Schema(example = "2027-02-14") LocalDate endDate) {
}
