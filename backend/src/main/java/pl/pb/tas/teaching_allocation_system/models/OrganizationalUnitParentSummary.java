package pl.pb.tas.teaching_allocation_system.models;

import io.swagger.v3.oas.annotations.media.Schema;
import pl.pb.tas.teaching_allocation_system.models.enums.UnitType;

/**
 * Short description of a unit's parent returned in unit details.
 */
@Schema(description = "Summary of the parent organizational unit.")
public record OrganizationalUnitParentSummary(
        @Schema(example = "1") Long id,
        @Schema(example = "FACULTY") UnitType unitType,
        @Schema(example = "Wydział Informatyki") String name,
        @Schema(example = "WI", nullable = true) String shortName) {
}
