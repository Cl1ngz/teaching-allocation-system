package pl.pb.tas.teaching_allocation_system.repositories;

import java.util.Collection;
import java.util.List;
import java.util.Set;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import pl.pb.tas.teaching_allocation_system.models.entities.ClassGroup;

public interface ClassGroupRepository extends JpaRepository<ClassGroup, Long> {

	List<ClassGroup> findByOfferingIdOrderByGroupCodeAsc(Long offeringId);

	/** Class types from the given set that any group of the course's offerings uses. */
	@Query("""
			select distinct g.classType.id
			from ClassGroup g
			where g.offering.course.id = :courseId
				and g.classType.id in :classTypeIds
			""")
	Set<Long> findUsedClassTypeIds(@Param("courseId") Long courseId,
			@Param("classTypeIds") Collection<Long> classTypeIds);
}
