package pl.pb.tas.teaching_allocation_system.models;

import io.swagger.v3.oas.annotations.media.Schema;
import pl.pb.tas.teaching_allocation_system.models.enums.UnitType;

/**
 * Detailed view of a single organizational unit with its parent and count of current employments.
 */
@Schema(description = "Organizational unit details including parent and current employments count.")
public record OrganizationalUnitDetail(
        @Schema(example = "3") Long id,
        @Schema(example = "DEPARTMENT") UnitType unitType,
        @Schema(example = "Katedra Oprogramowania") String name,
        @Schema(example = "KO", nullable = true) String shortName,
        @Schema(example = "DEV-K11", nullable = true) String usosId,
        @Schema(example = "true") boolean active,
        @Schema(description = "Parent unit, null for faculties.", nullable = true) OrganizationalUnitParentSummary parent,
        @Schema(description = "Number of employments active in this unit today.", example = "2") long currentEmploymentsCount) {
}
