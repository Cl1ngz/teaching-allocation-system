package pl.pb.tas.teaching_allocation_system.models;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

import io.swagger.v3.oas.annotations.media.Schema;
import pl.pb.tas.teaching_allocation_system.models.enums.UnitType;

/**
 * Organizational unit returned in list or tree view.
 * In flat view {@code children} is omitted; in tree view it contains nested child units.
 */
@Schema(description = "Organizational unit in tree or flat view.")
public record OrganizationalUnitNode(
        @Schema(example = "1") Long id,
        @Schema(example = "FACULTY") UnitType unitType,
        @Schema(example = "Wydział Informatyki") String name,
        @Schema(example = "WI", nullable = true) String shortName,
        @Schema(example = "DEV-W1", nullable = true) String usosId,
        @Schema(example = "true") boolean active,
        @Schema(description = "Parent unit id, null for faculties.", example = "1", nullable = true) Long parentId,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        @Schema(description = "Nested child units (present only when view=tree).")
        List<OrganizationalUnitNode> children) {
}
