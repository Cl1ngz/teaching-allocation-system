package pl.pb.tas.teaching_allocation_system.models;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Public API representation of a teaching specialization.
 */
@Schema(description = "Teaching specialization dictionary entry.")
public record SpecializationResponse(
		@Schema(example = "1") Long id,
		@Schema(example = "AI_ML") String code,
		@Schema(example = "Sztuczna inteligencja i uczenie maszynowe") String name,
		@Schema(example = "Przedmioty z zakresu AI/ML", nullable = true) String description) {
}
