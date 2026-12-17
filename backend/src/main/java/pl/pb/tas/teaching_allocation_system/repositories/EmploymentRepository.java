package pl.pb.tas.teaching_allocation_system.repositories;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import pl.pb.tas.teaching_allocation_system.models.entities.Employment;
import pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType;

public interface EmploymentRepository extends JpaRepository<Employment, Long> {

	/** Employment history of a teacher, newest first, with unit and position in the same query. */
	@EntityGraph(attributePaths = { "unit", "position" })
	List<Employment> findByTeacherIdOrderByValidFromDesc(Long teacherId);

	@EntityGraph(attributePaths = { "teacher", "unit", "position" })
	Optional<Employment> findWithDetailsById(Long id);

	/**
	 * Whether the teacher has an employment of the given type, other than {@code excludeId},
	 * whose period overlaps [start, end] (borders included; {@code end} null = open-ended) (SF-62).
	 */
	@Query("""
			select count(e) > 0 from Employment e
			where e.teacher.id = :teacherId
				and e.employmentType = :type
				and (:excludeId is null or e.id <> :excludeId)
				and (e.validTo is null or e.validTo >= :start)
				and e.validFrom <= coalesce(:end, e.validFrom)
			""")
	boolean existsOverlapping(@Param("teacherId") Long teacherId,
			@Param("type") EmploymentType type,
			@Param("start") LocalDate start,
			@Param("end") LocalDate end,
			@Param("excludeId") Long excludeId);

	/** Employment of the given type in force on the day, with its unit; the oldest one if data overlaps (SF-62). */
	@EntityGraph(attributePaths = "unit")
	@Query("""
			select e from Employment e
			where e.teacher.id = :teacherId
				and e.employmentType = :type
				and e.validFrom <= :date
				and (e.validTo is null or e.validTo >= :date)
			order by e.id
			limit 1
			""")
	Optional<Employment> findActiveOn(@Param("teacherId") Long teacherId,
			@Param("type") EmploymentType type,
			@Param("date") LocalDate date);

	/** Number of employments in force in the given unit on the given date. */
	@Query("""
			select count(e) from Employment e
			where e.unit.id = :unitId
				and e.validFrom <= :date
				and (e.validTo is null or e.validTo >= :date)
			""")
	long countActiveByUnitIdOn(@Param("unitId") Long unitId, @Param("date") LocalDate date);

	/**
	 * Employments of a teacher whose period overlaps [start, end] (borders included),
	 * oldest first, with the position loaded in the same query (SF-40).
	 */
	@EntityGraph(attributePaths = "position")
	@Query("""
			select e from Employment e
			where e.teacher.id = :teacherId
				and e.validFrom <= :end
				and (e.validTo is null or e.validTo >= :start)
			order by e.validFrom, e.id
			""")
	List<Employment> findOverlapping(@Param("teacherId") Long teacherId,
			@Param("start") LocalDate start,
			@Param("end") LocalDate end);

	/**
	 * Employments of all active teachers whose period overlaps [start, end] (borders included),
	 * per teacher oldest first, with the position loaded in the same query (SF-61).
	 */
	@EntityGraph(attributePaths = "position")
	@Query("""
			select e from Employment e
			where e.teacher.active = true
				and e.validFrom <= :end
				and (e.validTo is null or e.validTo >= :start)
			order by e.teacher.id, e.validFrom, e.id
			""")
	List<Employment> findOverlappingForActiveTeachers(@Param("start") LocalDate start,
			@Param("end") LocalDate end);
}
