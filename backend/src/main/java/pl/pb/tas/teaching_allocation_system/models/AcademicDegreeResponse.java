package pl.pb.tas.teaching_allocation_system.models;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Academic degree from the dictionary.
 *
 * @param id        identifier
 * @param code      stable code (e.g. DR_HAB)
 * @param name      display name
 * @param rankOrder rank used for sorting; a higher value means a higher degree
 */
@Schema(description = "Academic degree dictionary entry.")
public record AcademicDegreeResponse(
        @Schema(example = "2") Long id,
        @Schema(example = "DR") String code,
        @Schema(example = "doktor") String name,
        @Schema(description = "Higher value means a higher degree.", example = "20") int rankOrder) {
}
