package pl.pb.tas.teaching_allocation_system.repositories;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import pl.pb.tas.teaching_allocation_system.models.StudyProgramListItem;
import pl.pb.tas.teaching_allocation_system.models.entities.StudyProgram;

public interface StudyProgramRepository extends JpaRepository<StudyProgram, Long> {

	Optional<StudyProgram> findByCode(String code);

	Optional<StudyProgram> findByUsosId(String usosId);

	/** Study program with its unit loaded in the same query. */
	@EntityGraph(attributePaths = {"unit"})
	Optional<StudyProgram> findWithUnitById(Long id);

	/**
	 * Compare-and-set version bump for a study program plan replacement:
	 * increments the version only if it still equals the version the client
	 * read. Returns 0 when another change won the race (409 in the service).
	 * A bulk update is needed because replacing course_programs rows does
	 * not dirty the program entity itself, so its @Version would not move.
	 */
	@Modifying
	@Query("update StudyProgram p set p.version = p.version + 1 where p.id = :id and p.version = :expectedVersion")
	int incrementVersion(@Param("id") Long id, @Param("expectedVersion") Long expectedVersion);

	/**
	 * Study program list with optional filters. A null parameter disables the
	 * filter. The search pattern q matches code or name, case-insensitively.
	 */
	@Query("""
			select new pl.pb.tas.teaching_allocation_system.models.StudyProgramListItem(
				p.id, p.code, p.name, p.level, p.usosId, p.active, u.id, u.name)
			from StudyProgram p
				join p.unit u
			where (:unitId is null or u.id = :unitId)
				and (:active is null or p.active = :active)
				and (:q is null or lower(p.code) like :q or lower(p.name) like :q)
			""")
	Page<StudyProgramListItem> findListItems(@Param("unitId") Long unitId, @Param("active") Boolean active,
			@Param("q") String q, Pageable pageable);
}
