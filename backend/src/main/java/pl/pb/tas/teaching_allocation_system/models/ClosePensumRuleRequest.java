package pl.pb.tas.teaching_allocation_system.models;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * Request to close an open pensum rule by setting its end date.
 */
@Schema(description = "End date for closing an open pensum rule.")
public record ClosePensumRuleRequest(
        @NotNull @Schema(description = "Last day the rule is in force (inclusive, must be >= validFrom).",
                example = "2026-09-30") LocalDate validTo) {
}
