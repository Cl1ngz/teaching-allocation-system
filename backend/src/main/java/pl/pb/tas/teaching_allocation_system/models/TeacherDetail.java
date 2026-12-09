package pl.pb.tas.teaching_allocation_system.models;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Full API representation of a single teacher: personal data, academic degree,
 * active flag, current primary employment (if any) and full employment history.
 */
@Schema(description = "Teacher details including academic degree, current primary employment and all employments.")
public record TeacherDetail(
		@Schema(example = "7") Long id,
		@Schema(example = "Jan") String firstName,
		@Schema(example = "Kowalski") String lastName,
		@Schema(example = "jan.kowalski@pb.edu.pl") String email,
		@Schema(example = "USOS-123", nullable = true) String usosId,
		@Schema(example = "true") boolean active,
		@Schema(example = "2") Long academicDegreeId,
		@Schema(example = "DR") String degreeCode,
		@Schema(example = "doktor") String degreeName,
		@Schema(description = "Current primary employment unit id, null if none.", example = "3", nullable = true) Long currentUnitId,
		@Schema(description = "Current primary employment unit name, null if none.", example = "Katedra Oprogramowania", nullable = true) String currentUnitName,
		@Schema(description = "Current primary employment position name, null if none.", example = "adiunkt", nullable = true) String currentPositionName,
		@Schema(description = "All employments of this teacher, newest first.") List<TeacherEmploymentItem> employments,
		@Schema(description = "Specializations and competence levels of this teacher.") List<TeacherSpecializationItem> specializations) {
}
