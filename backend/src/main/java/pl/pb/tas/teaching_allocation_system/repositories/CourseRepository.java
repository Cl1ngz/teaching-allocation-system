package pl.pb.tas.teaching_allocation_system.repositories;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import pl.pb.tas.teaching_allocation_system.models.CourseListItem;
import pl.pb.tas.teaching_allocation_system.models.entities.Course;

public interface CourseRepository extends JpaRepository<Course, Long> {

	Optional<Course> findByCode(String code);

	Optional<Course> findByUsosId(String usosId);

	/** Course with unit and minimum degree loaded in the same query. */
	@EntityGraph(attributePaths = {"unit", "minDegree"})
	Optional<Course> findWithUnitAndMinDegreeById(Long id);

	/**
	 * Course list with optional filters. A null parameter disables the filter.
	 * The search pattern q matches code or name, case-insensitively.
	 */
	@Query("""
			select new pl.pb.tas.teaching_allocation_system.models.CourseListItem(
				c.id, c.code, c.name, c.nameEn, c.ects, u.id, u.name, c.active)
			from Course c
				join c.unit u
			where (:unitId is null or u.id = :unitId)
				and (:studyProgramId is null or exists (
					select cp.id.courseId from CourseProgram cp
					where cp.id.courseId = c.id and cp.id.studyProgramId = :studyProgramId))
				and (:active is null or c.active = :active)
				and (:q is null or lower(c.code) like :q or lower(c.name) like :q or lower(c.nameEn) like :q)
			""")
	Page<CourseListItem> findListItems(@Param("unitId") Long unitId, @Param("studyProgramId") Long studyProgramId,
			@Param("active") Boolean active, @Param("q") String q, Pageable pageable);
}
