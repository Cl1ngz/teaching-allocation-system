package pl.pb.tas.teaching_allocation_system.repositories;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import pl.pb.tas.teaching_allocation_system.models.TeacherSummary;
import pl.pb.tas.teaching_allocation_system.models.entities.Teacher;

public interface TeacherRepository extends JpaRepository<Teacher, Long> {

	/**
	 * Teacher list for the given day in a single SQL query: degree plus the
	 * PRIMARY employment in force on that day (left join, so teachers without
	 * one are included with empty unit and position).
	 */
	@Query("""
			select new pl.pb.tas.teaching_allocation_system.models.TeacherSummary(
				t.id, t.firstName, t.lastName, t.email, t.active,
				d.code, d.name,
				u.id, u.name, p.name)
			from Teacher t
				join t.academicDegree d
				left join Employment e
					on e.teacher = t
					and e.employmentType = pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType.PRIMARY
					and e.validFrom <= :date
					and (e.validTo is null or e.validTo >= :date)
				left join e.unit u
				left join e.position p
			order by t.lastName, t.firstName, t.id
			""")
	List<TeacherSummary> findAllSummaries(@Param("date") LocalDate date);

	@Query("""
			select new pl.pb.tas.teaching_allocation_system.models.TeacherSummary(
				t.id, t.firstName, t.lastName, t.email, t.active,
				d.code, d.name,
				u.id, u.name, p.name)
			from Teacher t
				join t.academicDegree d
				left join Employment e
					on e.teacher = t
					and e.employmentType = pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType.PRIMARY
					and e.validFrom <= :date
					and (e.validTo is null or e.validTo >= :date)
					and e.id = (
						select min(e2.id)
						from Employment e2
						where e2.teacher = t
							and e2.employmentType = pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType.PRIMARY
							and e2.validFrom <= :date
							and (e2.validTo is null or e2.validTo >= :date)
					)
				left join e.unit u
				left join e.position p
			where (:active is null or t.active = :active)
				and (:unitId is null or u.id = :unitId)
				and (:q is null or lower(t.firstName) like :q or lower(t.lastName) like :q or lower(t.email) like :q)
			""")
	Page<TeacherSummary> findSummaries(@Param("date") LocalDate date,
			@Param("active") Boolean active,
			@Param("unitId") Long unitId,
			@Param("q") String q,
			Pageable pageable);

	default Page<TeacherSummary> findSummaries(LocalDate date, Pageable pageable) {
		return findSummaries(date, null, null, null, pageable);
	}

	Optional<Teacher> findByEmailIgnoreCase(String email);

	Optional<Teacher> findByUsosId(String usosId);

	/** Teacher entity with the degree loaded in the same query. */
	@EntityGraph(attributePaths = "academicDegree")
	Optional<Teacher> findWithDegreeById(Long id);

	/** Teacher entities with the degree loaded in the same query. */
	@EntityGraph(attributePaths = "academicDegree")
	List<Teacher> findAllByOrderByLastNameAscFirstNameAsc();

	/** Active teachers, e.g. for recalculating the pensum of a whole academic year (SF-40). */
	List<Teacher> findByActiveTrueOrderByIdAsc();
}
