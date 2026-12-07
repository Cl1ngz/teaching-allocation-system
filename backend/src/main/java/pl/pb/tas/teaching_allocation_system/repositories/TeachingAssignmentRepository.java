package pl.pb.tas.teaching_allocation_system.repositories;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import pl.pb.tas.teaching_allocation_system.models.entities.TeachingAssignment;
import pl.pb.tas.teaching_allocation_system.models.enums.AssignmentStatus;

public interface TeachingAssignmentRepository extends JpaRepository<TeachingAssignment, Long> {

	/** Assignments of a group with their teachers loaded in the same query. */
	@EntityGraph(attributePaths = "teacher")
	List<TeachingAssignment> findByClassGroupId(Long classGroupId);

	List<TeachingAssignment> findByTeacherIdAndStatus(Long teacherId, AssignmentStatus status);

	/**
	 * Share sums per group for the assignment cover of one or more offerings.
	 * The caller decides which statuses count (CANCELLED never does).
	 */
	@Query("""
			select a.classGroup.id as groupId, sum(a.sharePercent) as shareSum
			from TeachingAssignment a
			where a.classGroup.offering.id in :offeringIds
				and a.status <> :excluded
			group by a.classGroup.id
			""")
	List<GroupShareRow> sumSharesByOfferingIds(@Param("offeringIds") Collection<Long> offeringIds,
			@Param("excluded") AssignmentStatus excluded);

	/** Assignment share aggregation row (see sumSharesByOfferingIds). */
	interface GroupShareRow {
		Long getGroupId();
		BigDecimal getShareSum();
	}
}
