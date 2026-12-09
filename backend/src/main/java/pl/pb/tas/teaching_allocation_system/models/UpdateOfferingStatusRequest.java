package pl.pb.tas.teaching_allocation_system.models;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import pl.pb.tas.teaching_allocation_system.models.enums.OfferingStatus;

/**
 * Body of PATCH /api/v1/offerings/{id}. The status can only move one step:
 * PLANNED from/to OPEN from/to CLOSED.
 */
public record UpdateOfferingStatusRequest(
		@NotNull
		@Schema(description = "New status; must be one step away from the current one.",
				example = "OPEN")
		OfferingStatus status) {
}
