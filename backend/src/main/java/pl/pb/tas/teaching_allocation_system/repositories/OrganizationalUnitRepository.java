package pl.pb.tas.teaching_allocation_system.repositories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import pl.pb.tas.teaching_allocation_system.models.entities.OrganizationalUnit;

public interface OrganizationalUnitRepository extends JpaRepository<OrganizationalUnit, Long> {

	/** Top level of the hierarchy (faculties). */
	List<OrganizationalUnit> findByParentIsNullOrderByNameAsc();

	/** Direct children of a unit. */
	List<OrganizationalUnit> findByParentIdOrderByNameAsc(Long parentId);

	/** All units with their parent loaded in a single query, ordered alphabetically. */
	@Query("select u from OrganizationalUnit u left join fetch u.parent order by u.name asc, u.id asc")
	List<OrganizationalUnit> findAllWithParentOrderByNameAsc();

	@Query("select u from OrganizationalUnit u left join fetch u.parent where u.id = :id")
	Optional<OrganizationalUnit> findWithParentById(@Param("id") Long id);

	Optional<OrganizationalUnit> findByUsosId(String usosId);

	boolean existsByParentId(Long parentId);

	boolean existsByParentIdAndActiveTrue(Long parentId);
}
