package pl.pb.tas.teaching_allocation_system.models;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import pl.pb.tas.teaching_allocation_system.models.enums.StudyLevel;

/**
 * Body of POST /api/v1/study-programs. The 'active' flag is not part of the
 * payload: a new study program is always active and only the
 * activate/deactivate endpoints change that flag.
 */
public record CreateStudyProgramRequest(
		@NotNull Long unitId,
		@NotBlank @Size(max = 50) String code,
		@NotBlank @Size(max = 255) String name,
		@NotNull StudyLevel level,
		@Size(max = 50) String usosId) {
}
