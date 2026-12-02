package pl.pb.tas.teaching_allocation_system.repositories;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import pl.pb.tas.teaching_allocation_system.models.entities.Semester;

public interface SemesterRepository extends JpaRepository<Semester, Long> {

	List<Semester> findByAcademicYearIdOrderByStartDateAsc(Long academicYearId);

	/** Semesters of many academic years in one query (avoids N+1 in the year list). */
	List<Semester> findByAcademicYearIdInOrderByStartDateAsc(Collection<Long> academicYearIds);
}
