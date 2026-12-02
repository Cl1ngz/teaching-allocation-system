package pl.pb.tas.teaching_allocation_system.models;

import java.time.LocalDate;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Academic year with its semesters (ordered by start date).")
public record AcademicYearResponse(
        @Schema(example = "1") Long id,
        @Schema(example = "2026/2027") String label,
        @Schema(example = "2026-10-01") LocalDate startDate,
        @Schema(example = "2027-09-30") LocalDate endDate,
        List<SemesterResponse> semesters) {
}
