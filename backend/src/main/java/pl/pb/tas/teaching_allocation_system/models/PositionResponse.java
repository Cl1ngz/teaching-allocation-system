package pl.pb.tas.teaching_allocation_system.models;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Position from the dictionary.
 *
 * @param id   identifier
 * @param code stable code (e.g. ADIUNKT)
 * @param name display name
 */
@Schema(description = "Position dictionary entry.")
public record PositionResponse(
        @Schema(example = "3") Long id,
        @Schema(example = "ADIUNKT") String code,
        @Schema(example = "adiunkt") String name) {
}
