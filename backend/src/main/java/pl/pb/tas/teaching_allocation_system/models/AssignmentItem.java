package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import pl.pb.tas.teaching_allocation_system.models.enums.AssignmentStatus;

/**
 * Teaching assignment returned by the API (SF-43). assignedHours is calculated
 * on the fly (groupHours x sharePercent / 100) and never stored (decision D4).
 */
@Schema(description = "Teacher assigned to a class group with a percentage share.")
public record AssignmentItem(
		@Schema(example = "15") Long id,
		@Schema(example = "11") Long classGroupId,
		@Schema(example = "7") Long teacherId,
		@Schema(example = "Jan") String teacherFirstName,
		@Schema(example = "Kowalski") String teacherLastName,
		@Schema(example = "3") Long offeringId,
		@Schema(example = "INF-BD") String courseCode,
		@Schema(example = "Bazy danych") String courseName,
		@Schema(example = "LAB") String classTypeCode,
		@Schema(example = "laboratorium") String classTypeName,
		@Schema(example = "L1") String groupCode,
		@Schema(description = "Hours of the whole group.", example = "30.00") BigDecimal groupHours,
		@Schema(example = "50.00") BigDecimal sharePercent,
		@Schema(description = "groupHours x sharePercent / 100, rounded to 0.01.", example = "15.00")
		BigDecimal assignedHours,
		@Schema(example = "DRAFT") AssignmentStatus status,
		@Schema(description = "Optimistic locking version; send it back in PATCH.", example = "0") long version) {
}
