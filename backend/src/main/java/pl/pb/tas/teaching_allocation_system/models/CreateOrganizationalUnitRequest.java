package pl.pb.tas.teaching_allocation_system.models;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import pl.pb.tas.teaching_allocation_system.models.enums.UnitType;

/**
 * Request to create a new organizational unit.
 */
@Schema(description = "Organizational unit to create.")
public record CreateOrganizationalUnitRequest(
        @NotNull @Schema(example = "DEPARTMENT") UnitType unitType,
        @NotBlank @Size(max = 255) @Schema(example = "Katedra Sztucznej Inteligencji") String name,
        @Size(max = 50) @Schema(example = "KSI", nullable = true) String shortName,
        @Schema(description = "Parent unit id. Must be null for FACULTY, a FACULTY for DEPARTMENT, and a DEPARTMENT for DIVISION.",
                example = "1", nullable = true) Long parentId,
        @Size(max = 50) @Schema(description = "Optional unique USOS identifier.", example = "PB-KSI", nullable = true) String usosId) {
}
