package pl.pb.tas.teaching_allocation_system.repositories;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import pl.pb.tas.teaching_allocation_system.models.entities.TeacherDuty;

public interface TeacherDutyRepository extends JpaRepository<TeacherDuty, Long> {

	List<TeacherDuty> findByTeacherIdAndAcademicYearId(Long teacherId, Long academicYearId);

	@EntityGraph(attributePaths = { "academicYear", "dutyType" })
	List<TeacherDuty> findWithDetailsByTeacherIdAndAcademicYearIdOrderByIdAsc(Long teacherId, Long academicYearId);

	@EntityGraph(attributePaths = { "academicYear", "dutyType" })
	List<TeacherDuty> findWithDetailsByTeacherIdOrderByAcademicYearIdAscIdAsc(Long teacherId);

	@EntityGraph(attributePaths = { "teacher", "academicYear", "dutyType" })
	Optional<TeacherDuty> findWithDetailsById(Long id);

	/** Sum of the duty reductions per teacher in the academic year, one row per teacher (SF-61). */
	@Query("""
			select d.teacher.id as teacherId, sum(d.reductionHours) as reductionHours
			from TeacherDuty d
			where d.academicYear.id = :academicYearId
			group by d.teacher.id
			""")
	List<TeacherReduction> sumReductionsByTeacher(@Param("academicYearId") Long academicYearId);

	interface TeacherReduction {

		Long getTeacherId();

		BigDecimal getReductionHours();
	}
}
