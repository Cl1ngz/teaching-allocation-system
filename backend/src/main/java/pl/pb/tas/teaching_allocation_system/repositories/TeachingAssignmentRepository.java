package pl.pb.tas.teaching_allocation_system.repositories;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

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

	/** Group of an assignment, read before the group is locked. */
	@Query("select a.classGroup.id from TeachingAssignment a where a.id = :id")
	Optional<Long> findClassGroupIdById(@Param("id") Long id);

	/** One assignment with everything its API item shows. */
	@EntityGraph(attributePaths = { "teacher", "classGroup", "classGroup.classType",
			"classGroup.offering", "classGroup.offering.course" })
	Optional<TeachingAssignment> findWithDetailsById(Long id);

	/** All assignments of a group (CANCELLED included), with the data shown in the list. */
	@EntityGraph(attributePaths = { "teacher", "classGroup", "classGroup.classType",
			"classGroup.offering", "classGroup.offering.course" })
	List<TeachingAssignment> findWithDetailsByClassGroupIdOrderByIdAsc(Long classGroupId);

	/** Assignments of a teacher in a semester without the given status, in one query (SF-43). */
	@Query("""
			select a from TeachingAssignment a
			join fetch a.teacher
			join fetch a.classGroup g
			join fetch g.classType t
			join fetch g.offering o
			join fetch o.course c
			where a.teacher.id = :teacherId
				and o.semester.id = :semesterId
				and a.status <> :excluded
			order by c.code, t.code, g.groupCode
			""")
	List<TeachingAssignment> findByTeacherAndSemester(@Param("teacherId") Long teacherId,
			@Param("semesterId") Long semesterId,
			@Param("excluded") AssignmentStatus excluded);

	/** Assignments of a teacher in all semesters of an academic year, without the given status (SF-44). */
	@Query("""
			select a from TeachingAssignment a
			join fetch a.classGroup g
			join fetch g.classType t
			join fetch g.offering o
			join fetch o.course c
			join fetch o.semester s
			where a.teacher.id = :teacherId
				and s.academicYear.id = :academicYearId
				and a.status <> :excluded
			order by s.startDate, c.code, t.code, g.groupCode
			""")
	List<TeachingAssignment> findByTeacherAndAcademicYear(@Param("teacherId") Long teacherId,
			@Param("academicYearId") Long academicYearId,
			@Param("excluded") AssignmentStatus excluded);

	/** Assignment share aggregation row (see sumSharesByOfferingIds). */
	interface GroupShareRow {
		Long getGroupId();
		BigDecimal getShareSum();
	}
}
