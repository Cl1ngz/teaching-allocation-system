package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import pl.pb.tas.teaching_allocation_system.models.enums.AssignmentStatus;
import pl.pb.tas.teaching_allocation_system.models.enums.Term;

/** One assignment counted in a teacher's workload (SF-44). */
@Schema(description = "Non-cancelled assignment of the teacher in the academic year with its hours.")
public record WorkloadAssignmentItem(
		@Schema(example = "15") Long assignmentId,
		@Schema(example = "11") Long classGroupId,
		@Schema(example = "WINTER") Term term,
		@Schema(example = "INF-BD") String courseCode,
		@Schema(example = "Bazy danych") String courseName,
		@Schema(example = "LECTURE") String classTypeCode,
		@Schema(example = "1.50") BigDecimal hourWeight,
		@Schema(example = "W1") String groupCode,
		@Schema(example = "30.00") BigDecimal groupHours,
		@Schema(example = "50.00") BigDecimal sharePercent,
		@Schema(description = "groupHours x sharePercent / 100.", example = "15.00") BigDecimal hours,
		@Schema(description = "hours x hourWeight.", example = "22.50") BigDecimal weightedHours,
		@Schema(description = "DRAFT counts only in the planned variant.", example = "APPROVED") AssignmentStatus status) {
}
