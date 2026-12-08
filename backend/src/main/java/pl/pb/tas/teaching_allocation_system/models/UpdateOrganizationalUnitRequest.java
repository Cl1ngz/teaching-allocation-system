package pl.pb.tas.teaching_allocation_system.models;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import pl.pb.tas.teaching_allocation_system.models.enums.UnitType;

/**
 * Request to update an organizational unit, including moving it to another parent.
 */
@Schema(description = "Organizational unit data to update.")
public record UpdateOrganizationalUnitRequest(
        @Schema(description = "Optional unit type. If omitted, the current type is preserved.",
                example = "DEPARTMENT", nullable = true) UnitType unitType,
        @NotBlank @Size(max = 255) @Schema(example = "Katedra Oprogramowania") String name,
        @Size(max = 50) @Schema(example = "KO", nullable = true) String shortName,
        @Schema(description = "New parent unit id (must be null for FACULTY).", example = "2", nullable = true) Long parentId,
        @Size(max = 50) @Schema(description = "Optional unique USOS identifier.", example = "DEV-K11", nullable = true) String usosId) {
}
