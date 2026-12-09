package pl.pb.tas.teaching_allocation_system.repositories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import pl.pb.tas.teaching_allocation_system.models.entities.CourseClassHours;

public interface CourseClassHoursRepository extends JpaRepository<CourseClassHours, Long> {

	List<CourseClassHours> findByCourseId(Long courseId);

	/** Planned hours of one course for one class type; empty when the course does not have the type. */
	Optional<CourseClassHours> findByCourseIdAndClassTypeId(Long courseId, Long classTypeId);

	/** Hours of one course with the class type loaded in the same query. */
	@Query("select h from CourseClassHours h join fetch h.classType where h.course.id = :courseId")
	List<CourseClassHours> findWithClassTypeByCourseId(@Param("courseId") Long courseId);

	/** Removes all hours rows of a course before the updated set is inserted. */
	@Modifying
	@Query("delete from CourseClassHours h where h.course.id = :courseId")
	void deleteByCourseId(@Param("courseId") Long courseId);
}
