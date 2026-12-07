package pl.pb.tas.teaching_allocation_system.models;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * Body of POST /api/v1/employments/{id}/end.
 */
@Schema(description = "End date for closing an employment.")
public record EndEmploymentRequest(
		@NotNull @Schema(description = "Last day the employment is in force (inclusive, must be >= validFrom).",
				example = "2026-09-30") LocalDate validTo) {
}
