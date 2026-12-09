package pl.pb.tas.teaching_allocation_system.repositories;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import pl.pb.tas.teaching_allocation_system.models.StudyProgramCourseItem;
import pl.pb.tas.teaching_allocation_system.models.entities.CourseProgram;
import pl.pb.tas.teaching_allocation_system.models.entities.CourseProgramId;

public interface CourseProgramRepository extends JpaRepository<CourseProgram, CourseProgramId> {

	List<CourseProgram> findByStudyProgramIdOrderBySemesterNoAsc(Long studyProgramId);

	/** Course plan of one study program with the course fields loaded, by semester. */
	@Query("""
			select new pl.pb.tas.teaching_allocation_system.models.StudyProgramCourseItem(
				c.id, c.code, c.name, c.ects, cp.semesterNo, cp.mandatory)
			from CourseProgram cp
				join cp.course c
			where cp.id.studyProgramId = :studyProgramId
			order by cp.semesterNo asc, c.code asc
			""")
	List<StudyProgramCourseItem> findCourseItemsByStudyProgramId(@Param("studyProgramId") Long studyProgramId);

	/** Removes all course rows of a study program before the updated plan is inserted. */
	@Modifying
	@Query("delete from CourseProgram cp where cp.id.studyProgramId = :studyProgramId")
	void deleteByStudyProgramId(@Param("studyProgramId") Long studyProgramId);
}
