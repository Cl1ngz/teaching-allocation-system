package pl.pb.tas.teaching_allocation_system.models;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /api/v1/specializations.
 */
@Schema(description = "Specialization data to create.")
public record CreateSpecializationRequest(
		@NotBlank @Size(max = 50) @Schema(example = "AI_ML") String code,
		@NotBlank @Size(max = 150) @Schema(example = "Sztuczna inteligencja i uczenie maszynowe") String name,
		@Size(max = 2000) @Schema(example = "Przedmioty z zakresu AI/ML", nullable = true) String description) {
}
