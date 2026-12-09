package pl.pb.tas.teaching_allocation_system.models;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import pl.pb.tas.teaching_allocation_system.models.enums.StudyLevel;

/**
 * Body of PUT /api/v1/study-programs/{id}. Same fields as
 * {@link CreateStudyProgramRequest} plus the version the client read.
 */
public record UpdateStudyProgramRequest(
		@NotNull Long version,
		@NotNull Long unitId,
		@NotBlank @Size(max = 50) String code,
		@NotBlank @Size(max = 255) String name,
		@NotNull StudyLevel level,
		@Size(max = 50) String usosId) {
}
