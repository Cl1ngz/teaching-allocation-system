package pl.pb.tas.teaching_allocation_system.models;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /api/v1/teachers. The 'active' flag is not part of the payload:
 * a new teacher is always active and only the activate/deactivate endpoints
 * change that flag.
 */
@Schema(description = "Teacher data to create.")
public record CreateTeacherRequest(
		@NotBlank @Size(max = 100) @Schema(example = "Jan") String firstName,
		@NotBlank @Size(max = 100) @Schema(example = "Kowalski") String lastName,
		@NotBlank @Email @Size(max = 255) @Schema(example = "jan.kowalski@pb.edu.pl") String email,
		@NotNull @Schema(description = "Academic degree id.", example = "2") Long academicDegreeId,
		@Size(max = 50) @Schema(description = "Optional unique USOS identifier.", example = "USOS-123", nullable = true) String usosId) {
}
