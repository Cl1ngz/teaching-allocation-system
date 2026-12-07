package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.ClassGroupListItem;
import pl.pb.tas.teaching_allocation_system.models.CreateClassGroupRequest;
import pl.pb.tas.teaching_allocation_system.models.GenerateClassGroupsRequest;
import pl.pb.tas.teaching_allocation_system.models.UpdateClassGroupRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.ClassGroup;
import pl.pb.tas.teaching_allocation_system.models.entities.ClassType;
import pl.pb.tas.teaching_allocation_system.models.entities.CourseClassHours;
import pl.pb.tas.teaching_allocation_system.models.entities.CourseOffering;
import pl.pb.tas.teaching_allocation_system.models.enums.AssignmentStatus;
import pl.pb.tas.teaching_allocation_system.models.enums.OfferingStatus;
import pl.pb.tas.teaching_allocation_system.repositories.ClassGroupRepository;
import pl.pb.tas.teaching_allocation_system.repositories.ClassTypeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.CourseClassHoursRepository;
import pl.pb.tas.teaching_allocation_system.repositories.CourseOfferingRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeachingAssignmentRepository;

/**
 * Class groups of an offering: one class type of an offered course (e.g. lab
 * group L1). The hours default to the course's planned hours for the class
 * type; CANCELLED assignments never count towards the allocation.
 */
@Service
public class ClassGroupService {

	private static final int GROUP_CODE_MAX_LENGTH = 30;
	private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
	private static final BigDecimal ZERO_SHARE = new BigDecimal("0.00");

	private final ClassGroupRepository classGroupRepository;
	private final CourseOfferingRepository offeringRepository;
	private final ClassTypeRepository classTypeRepository;
	private final CourseClassHoursRepository classHoursRepository;
	private final TeachingAssignmentRepository assignmentRepository;

	public ClassGroupService(ClassGroupRepository classGroupRepository,
			CourseOfferingRepository offeringRepository, ClassTypeRepository classTypeRepository,
			CourseClassHoursRepository classHoursRepository,
			TeachingAssignmentRepository assignmentRepository) {
		this.classGroupRepository = classGroupRepository;
		this.offeringRepository = offeringRepository;
		this.classTypeRepository = classTypeRepository;
		this.classHoursRepository = classHoursRepository;
		this.assignmentRepository = assignmentRepository;
	}

	@Transactional
	public ClassGroupListItem createGroup(long offeringId, CreateClassGroupRequest request) {
		CourseOffering offering = requireNonClosedOffering(offeringId);
		ClassType classType = requireClassType(request.classTypeId());
		BigDecimal hours = resolveHours(offering, classType, request.hours());
		String groupCode = request.groupCode().trim();
		assertGroupCodesAvailable(offeringId, classType.getId(), List.of(groupCode));

		ClassGroup group = new ClassGroup(offering, classType, groupCode, hours);
		group.setStudentCount(request.studentCount());
		// A fresh group has no assignments yet, so the allocation is zero.
		return toListItem(classGroupRepository.save(group), ZERO_SHARE);
	}

	/**
	 * Creates groups codePrefix + 1 .. codePrefix + count. All-or-nothing: a
	 * single code collision rejects the whole request, so no half-patterns.
	 */
	@Transactional
	public List<ClassGroupListItem> generateGroups(long offeringId, GenerateClassGroupsRequest request) {
		CourseOffering offering = requireNonClosedOffering(offeringId);
		ClassType classType = requireClassType(request.classTypeId());
		BigDecimal hours = resolveHours(offering, classType, request.hours());
		String prefix = request.codePrefix().trim();
		assertCodesFit(prefix, request.count());

		List<String> codes = new ArrayList<>(request.count());
		for (int i = 1; i <= request.count(); i++) {
			codes.add(prefix + i);
		}
		assertGroupCodesAvailable(offeringId, classType.getId(), codes);

		List<ClassGroupListItem> created = new ArrayList<>(codes.size());
		for (String code : codes) {
			ClassGroup group = new ClassGroup(offering, classType, code, hours);
			group.setStudentCount(request.studentCount());
			// A fresh group has no assignments yet, so the allocation is zero.
			created.add(toListItem(classGroupRepository.save(group), ZERO_SHARE));
		}
		return created;
	}

	@Transactional(readOnly = true)
	public List<ClassGroupListItem> getGroups(long offeringId) {
		requireOffering(offeringId);
		List<ClassGroup> groups = classGroupRepository.findWithClassTypeByOfferingId(offeringId);
		if (groups.isEmpty()) {
			return List.of();
		}
		Map<Long, BigDecimal> shareSums = shareSumsByOffering(offeringId);
		return groups.stream()
				.map(group -> toListItem(group, shareSums.getOrDefault(group.getId(), ZERO_SHARE)))
				.toList();
	}

	@Transactional(readOnly = true)
	public ClassGroupListItem getGroup(long id) {
		ClassGroup group = requireGroup(id);
		return toListItem(group,
				shareSumsByOffering(group.getOffering().getId()).getOrDefault(group.getId(), ZERO_SHARE));
	}

	@Transactional
	public ClassGroupListItem updateGroup(long id, UpdateClassGroupRequest request) {
		ClassGroup group = requireGroup(id);
		if (!group.getVersion().equals(request.version())) {
			throw new ApplicationException(ErrorCode.CONFLICT,
					"The class group was changed by someone else. Reload it and try again.");
		}
		group.setHours(request.hours());
		group.setStudentCount(request.studentCount());
		classGroupRepository.saveAndFlush(group);
		return toListItem(group,
				shareSumsByOffering(group.getOffering().getId()).getOrDefault(group.getId(), ZERO_SHARE));
	}

	private ClassGroup requireGroup(long id) {
		return classGroupRepository.findWithClassTypeById(id)
				.orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND,
						"Class group " + id + " does not exist."));
	}

	private CourseOffering requireOffering(long offeringId) {
		return offeringRepository.findById(offeringId)
				.orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND,
						"Offering " + offeringId + " does not exist."));
	}

	/** CLOSED offerings do not take new groups; editing existing ones stays allowed. */
	private CourseOffering requireNonClosedOffering(long offeringId) {
		CourseOffering offering = requireOffering(offeringId);
		if (offering.getStatus() == OfferingStatus.CLOSED) {
			throw new ApplicationException(ErrorCode.CONFLICT,
					"Offering " + offeringId + " is closed; new groups cannot be added to it.");
		}
		return offering;
	}

	private ClassType requireClassType(Long classTypeId) {
		return classTypeRepository.findById(classTypeId)
				.orElseThrow(() -> ApplicationException.invalidField("classTypeId", "Exists",
						"class type does not exist"));
	}

	/**
	 * The course must have planned hours for the class type (400 otherwise);
	 * when the request carries no hours, those planned hours are the default.
	 */
	private BigDecimal resolveHours(CourseOffering offering, ClassType classType, BigDecimal requestedHours) {
		CourseClassHours planned = classHoursRepository
				.findByCourseIdAndClassTypeId(offering.getCourse().getId(), classType.getId())
				.orElseThrow(() -> ApplicationException.invalidField("classTypeId", "CourseClassType",
						"course does not have this class type"));
		return requestedHours == null ? planned.getHours() : requestedHours;
	}

	/** 409 CONFLICT when any code exists for the class type in the offering. */
	private void assertGroupCodesAvailable(long offeringId, Long classTypeId, List<String> groupCodes) {
		List<String> existing = classGroupRepository
				.findExistingGroupCodes(offeringId, classTypeId, groupCodes);
		if (!existing.isEmpty()) {
			String codes = existing.stream().sorted().collect(Collectors.joining(", "));
			throw new ApplicationException(ErrorCode.CONFLICT,
					"Group code " + codes + " already exists for this class type in the offering.");
		}
	}

	/** codePrefix + the largest number must fit the group code column. */
	private static void assertCodesFit(String prefix, int count) {
		int digits = String.valueOf(count).length();
		if (prefix.length() + digits > GROUP_CODE_MAX_LENGTH) {
			throw ApplicationException.invalidField("codePrefix", "GroupCodeLength",
					"codePrefix + number is longer than " + GROUP_CODE_MAX_LENGTH + " characters");
		}
	}

	private Map<Long, BigDecimal> shareSumsByOffering(long offeringId) {
		return assignmentRepository
				.sumSharesByOfferingIds(List.of(offeringId), AssignmentStatus.CANCELLED).stream()
				.collect(Collectors.toMap(TeachingAssignmentRepository.GroupShareRow::getGroupId,
						TeachingAssignmentRepository.GroupShareRow::getShareSum));
	}

	/** shareSum is the summed non-cancelled shares; ZERO_SHARE for a group without assignments. */
	private ClassGroupListItem toListItem(ClassGroup group, BigDecimal shareSum) {
		BigDecimal unallocated = group.getHours()
				.subtract(group.getHours().multiply(shareSum).divide(HUNDRED, 2, RoundingMode.HALF_UP));
		return new ClassGroupListItem(group.getId(), group.getOffering().getId(),
				group.getClassType().getId(), group.getClassType().getCode(), group.getGroupCode(),
				group.getHours(), group.getStudentCount(), shareSum, unallocated, group.getVersion());
	}
}
