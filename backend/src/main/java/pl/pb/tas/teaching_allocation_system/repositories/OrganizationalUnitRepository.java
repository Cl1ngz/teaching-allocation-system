package pl.pb.tas.teaching_allocation_system.repositories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import pl.pb.tas.teaching_allocation_system.models.entities.OrganizationalUnit;
import pl.pb.tas.teaching_allocation_system.models.enums.UnitType;

public interface OrganizationalUnitRepository extends JpaRepository<OrganizationalUnit, Long> {

	/** Top level of the hierarchy (faculties). */
	List<OrganizationalUnit> findByParentIsNullOrderByNameAsc();

	/** Direct children of a unit. */
	List<OrganizationalUnit> findByParentIdOrderByNameAsc(Long parentId);

	/**
	 * Units with their parent loaded in a single query, ordered alphabetically; a null
	 * {@code type} or {@code active} means no filter on it (SF-62).
	 */
	@Query("""
			select u from OrganizationalUnit u
			left join fetch u.parent
			where (:type is null or u.unitType = :type)
				and (:active is null or u.active = :active)
			order by u.name asc, u.id asc
			""")
	List<OrganizationalUnit> findAllWithParent(@Param("type") UnitType type, @Param("active") Boolean active);

	@Query("select u from OrganizationalUnit u left join fetch u.parent where u.id = :id")
	Optional<OrganizationalUnit> findWithParentById(@Param("id") Long id);

	Optional<OrganizationalUnit> findByUsosId(String usosId);

	boolean existsByParentId(Long parentId);

	boolean existsByParentIdAndActiveTrue(Long parentId);
}
