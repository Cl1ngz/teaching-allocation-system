package pl.pb.tas.teaching_allocation_system.models;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Teacher specialization entry returned by teacher specialization endpoints and teacher details.
 */
@Schema(description = "Specialization assigned to a teacher with competence level.")
public record TeacherSpecializationItem(
		@Schema(example = "1") Long specializationId,
		@Schema(example = "AI_ML") String code,
		@Schema(example = "Sztuczna inteligencja i uczenie maszynowe") String name,
		@Schema(description = "Competence level from 1 to 3.", example = "3", nullable = true) Short level) {
}
