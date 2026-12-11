package pl.pb.tas.teaching_allocation_system.repositories;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import pl.pb.tas.teaching_allocation_system.models.entities.Semester;
import pl.pb.tas.teaching_allocation_system.models.enums.Term;

public interface SemesterRepository extends JpaRepository<Semester, Long> {

	List<Semester> findByAcademicYearIdOrderByStartDateAsc(Long academicYearId);

	/** Whether the academic year already has a semester of the term (SF-62). */
	boolean existsByAcademicYearIdAndTerm(Long academicYearId, Term term);

	/** Semesters of many academic years in one query (avoids N+1 in the year list). */
	List<Semester> findByAcademicYearIdInOrderByStartDateAsc(Collection<Long> academicYearIds);
}
