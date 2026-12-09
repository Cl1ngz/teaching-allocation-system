package pl.pb.tas.teaching_allocation_system.repositories;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import pl.pb.tas.teaching_allocation_system.models.entities.ClassGroup;

public interface ClassGroupRepository extends JpaRepository<ClassGroup, Long> {

	List<ClassGroup> findByOfferingIdOrderByGroupCodeAsc(Long offeringId);

	/** Groups of an offering with their class types, ordered for display. */
	@Query("""
			select g from ClassGroup g
			join fetch g.classType
			where g.offering.id = :offeringId
			order by g.classType.code, g.groupCode
			""")
	List<ClassGroup> findWithClassTypeByOfferingId(@Param("offeringId") Long offeringId);

	/** One group with its class type loaded in the same query. */
	@Query("select g from ClassGroup g join fetch g.classType where g.id = :id")
	Optional<ClassGroup> findWithClassTypeById(@Param("id") Long id);

	/** Group codes from the given set that already exist for the class type in the offering. */
	@Query("""
			select g.groupCode from ClassGroup g
			where g.offering.id = :offeringId
				and g.classType.id = :classTypeId
				and g.groupCode in :groupCodes
			""")
	List<String> findExistingGroupCodes(@Param("offeringId") Long offeringId,
			@Param("classTypeId") Long classTypeId, @Param("groupCodes") Collection<String> groupCodes);

	/**
	 * Minimal group data of several offerings, for the assignment cover of the
	 * offering list: one row per group.
	 */
	@Query("""
			select g.id as groupId, g.offering.id as offeringId, g.hours as hours
			from ClassGroup g
			where g.offering.id in :offeringIds
			""")
	List<GroupRow> findGroupRowsByOfferingIds(@Param("offeringIds") Collection<Long> offeringIds);

	/** Class types from the given set that any group of the course's offerings uses. */
	@Query("""
			select distinct g.classType.id
			from ClassGroup g
			where g.offering.course.id = :courseId
				and g.classType.id in :classTypeIds
			""")
	Set<Long> findUsedClassTypeIds(@Param("courseId") Long courseId,
			@Param("classTypeIds") Collection<Long> classTypeIds);

	/** Group row of the offering list aggregation (see findGroupRowsByOfferingIds). */
	interface GroupRow {
		Long getGroupId();
		Long getOfferingId();
		BigDecimal getHours();
	}

	/**
	 * Group locked for writing (SELECT ... FOR UPDATE) until the end of the transaction.
	 * Every change of the group's assignments takes this lock first, so share sums and
	 * statuses are checked and changed one transaction at a time (SF-43).
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select g from ClassGroup g where g.id = :id")
	Optional<ClassGroup> findForUpdateById(@Param("id") Long id);
}
