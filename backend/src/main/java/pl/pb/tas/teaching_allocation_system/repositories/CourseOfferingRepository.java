package pl.pb.tas.teaching_allocation_system.repositories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import pl.pb.tas.teaching_allocation_system.models.entities.CourseOffering;
import pl.pb.tas.teaching_allocation_system.models.enums.OfferingStatus;

public interface CourseOfferingRepository extends JpaRepository<CourseOffering, Long> {

	Optional<CourseOffering> findByCourseIdAndSemesterId(Long courseId, Long semesterId);

	/**
	 * Offerings of a semester with the course (and its unit) loaded in the same query; a null
	 * {@code unitId} or {@code status} means no filter on it (SF-62).
	 */
	@Query("""
			select o from CourseOffering o
			join fetch o.course c
			join fetch c.unit u
			where o.semester.id = :semesterId
				and (:unitId is null or u.id = :unitId)
				and (:status is null or o.status = :status)
			order by c.code, o.id
			""")
	List<CourseOffering> findWithCourseBySemesterId(@Param("semesterId") Long semesterId,
			@Param("unitId") Long unitId,
			@Param("status") OfferingStatus status);

	/** One offering with the course (and its unit) loaded in the same query. */
	@Query("""
			select o from CourseOffering o
			join fetch o.course c
			join fetch c.unit
			where o.id = :id
			""")
	Optional<CourseOffering> findWithCourseById(@Param("id") Long id);
}
