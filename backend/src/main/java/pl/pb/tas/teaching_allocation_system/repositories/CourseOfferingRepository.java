package pl.pb.tas.teaching_allocation_system.repositories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import pl.pb.tas.teaching_allocation_system.models.entities.CourseOffering;

public interface CourseOfferingRepository extends JpaRepository<CourseOffering, Long> {

	Optional<CourseOffering> findByCourseIdAndSemesterId(Long courseId, Long semesterId);

	/** Offerings of a semester with the course (and its unit) loaded in the same query. */
	@Query("""
			select o from CourseOffering o
			join fetch o.course c
			join fetch c.unit
			where o.semester.id = :semesterId
			order by c.code, o.id
			""")
	List<CourseOffering> findWithCourseBySemesterId(@Param("semesterId") Long semesterId);

	/** One offering with the course (and its unit) loaded in the same query. */
	@Query("""
			select o from CourseOffering o
			join fetch o.course c
			join fetch c.unit
			where o.id = :id
			""")
	Optional<CourseOffering> findWithCourseById(@Param("id") Long id);
}
