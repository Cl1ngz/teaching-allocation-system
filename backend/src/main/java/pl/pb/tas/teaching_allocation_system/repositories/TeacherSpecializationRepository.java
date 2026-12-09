package pl.pb.tas.teaching_allocation_system.repositories;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import pl.pb.tas.teaching_allocation_system.models.entities.TeacherSpecialization;
import pl.pb.tas.teaching_allocation_system.models.entities.TeacherSpecializationId;

public interface TeacherSpecializationRepository extends JpaRepository<TeacherSpecialization, TeacherSpecializationId> {

	List<TeacherSpecialization> findByTeacherId(Long teacherId);

	@EntityGraph(attributePaths = "specialization")
	List<TeacherSpecialization> findWithSpecializationByTeacherIdOrderBySpecializationNameAsc(Long teacherId);

	@Modifying
	@Query("delete from TeacherSpecialization ts where ts.id.teacherId = :teacherId")
	void deleteByTeacherId(@Param("teacherId") Long teacherId);
}
