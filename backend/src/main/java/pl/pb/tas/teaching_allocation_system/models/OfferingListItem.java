package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import pl.pb.tas.teaching_allocation_system.models.enums.OfferingStatus;

/**
 * Course offering with its assignment cover. Assignments with the CANCELLED
 * status never count towards the cover only DRAFT and APPROVED
 * shares are summed.
 */
public record OfferingListItem(
		@Schema(example = "3") long id,
		@Schema(example = "1") long semesterId,
		@Schema(example = "7") long courseId,
		@Schema(example = "INF-101") String courseCode,
		@Schema(example = "Algorytmy i struktury danych") String courseName,
		OfferingStatus status,
		@Schema(description = "Groups of this offering, all class types.", example = "4") long groupCount,
		@Schema(description = "Groups whose DRAFT and APPROVED assignment shares sum to at least 100%.",
				example = "1") long fullyAssignedGroupCount,
		@Schema(description = "Hours assigned to teachers (group hours x share), DRAFT and APPROVED only.",
				example = "30.00") BigDecimal assignedHours,
		@Schema(description = "Hours summed over all groups of this offering.", example = "120.00")
		BigDecimal totalHours,
		@Schema(description = "Optimistic locking version")
		long version) {
}
