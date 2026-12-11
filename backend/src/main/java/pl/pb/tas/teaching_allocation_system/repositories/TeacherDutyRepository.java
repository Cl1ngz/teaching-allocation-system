package pl.pb.tas.teaching_allocation_system.repositories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import pl.pb.tas.teaching_allocation_system.models.entities.TeacherDuty;

public interface TeacherDutyRepository extends JpaRepository<TeacherDuty, Long> {

	List<TeacherDuty> findByTeacherIdAndAcademicYearId(Long teacherId, Long academicYearId);

	@EntityGraph(attributePaths = { "academicYear", "dutyType" })
	List<TeacherDuty> findWithDetailsByTeacherIdAndAcademicYearIdOrderByIdAsc(Long teacherId, Long academicYearId);

	@EntityGraph(attributePaths = { "academicYear", "dutyType" })
	List<TeacherDuty> findWithDetailsByTeacherIdOrderByAcademicYearIdAscIdAsc(Long teacherId);

	@EntityGraph(attributePaths = { "teacher", "academicYear", "dutyType" })
	Optional<TeacherDuty> findWithDetailsById(Long id);
}
