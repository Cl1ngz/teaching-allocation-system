package pl.pb.tas.teaching_allocation_system.models;

import pl.pb.tas.teaching_allocation_system.models.enums.StudyLevel;

/**
 * Public API representation of one study program on the paginated list.
 */
public record StudyProgramListItem(
		Long id,
		String code,
		String name,
		StudyLevel level,
		String usosId,
		boolean active,
		Long unitId,
		String unitName) {
}
