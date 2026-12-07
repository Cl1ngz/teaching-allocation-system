package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.CreateOfferingRequest;
import pl.pb.tas.teaching_allocation_system.models.OfferingListItem;
import pl.pb.tas.teaching_allocation_system.models.UpdateOfferingStatusRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.Course;
import pl.pb.tas.teaching_allocation_system.models.entities.CourseOffering;
import pl.pb.tas.teaching_allocation_system.models.entities.Semester;
import pl.pb.tas.teaching_allocation_system.models.enums.AssignmentStatus;
import pl.pb.tas.teaching_allocation_system.models.enums.OfferingStatus;
import pl.pb.tas.teaching_allocation_system.repositories.ClassGroupRepository;
import pl.pb.tas.teaching_allocation_system.repositories.CourseOfferingRepository;
import pl.pb.tas.teaching_allocation_system.repositories.CourseRepository;
import pl.pb.tas.teaching_allocation_system.repositories.SemesterRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeachingAssignmentRepository;

/**
 * Course offerings: which courses are taught in which semesters. The status is
 * a one-step chain PLANNED from/to OPEN from/to CLOSED. The list carries the
 * assignment cover of each offering: group counts, assigned hours and total
 * hours, with CANCELLED assignments ignored.
 */
@Service
public class OfferingService {

	/** Only one step in each direction is a legal status change. */
	private static final Map<OfferingStatus, Set<OfferingStatus>> ALLOWED_TRANSITIONS = Map.of(
			OfferingStatus.PLANNED, EnumSet.of(OfferingStatus.OPEN),
			OfferingStatus.OPEN, EnumSet.of(OfferingStatus.PLANNED, OfferingStatus.CLOSED),
			OfferingStatus.CLOSED, EnumSet.of(OfferingStatus.OPEN));

	private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
	private static final BigDecimal ZERO_HOURS = new BigDecimal("0.00");

	private final CourseOfferingRepository offeringRepository;
	private final SemesterRepository semesterRepository;
	private final CourseRepository courseRepository;
	private final ClassGroupRepository classGroupRepository;
	private final TeachingAssignmentRepository assignmentRepository;

	public OfferingService(CourseOfferingRepository offeringRepository, SemesterRepository semesterRepository,
			CourseRepository courseRepository, ClassGroupRepository classGroupRepository,
			TeachingAssignmentRepository assignmentRepository) {
		this.offeringRepository = offeringRepository;
		this.semesterRepository = semesterRepository;
		this.courseRepository = courseRepository;
		this.classGroupRepository = classGroupRepository;
		this.assignmentRepository = assignmentRepository;
	}

	@Transactional
	public OfferingListItem createOffering(long semesterId, CreateOfferingRequest request) {
		Semester semester = requireSemester(semesterId);
		Course course = requireActiveCourse(request.courseId());
		offeringRepository.findByCourseIdAndSemesterId(course.getId(), semester.getId())
				.ifPresent(existing -> {
					throw new ApplicationException(ErrorCode.CONFLICT,
							"Course " + course.getCode() + " is already offered in semester " + semesterId + ".");
				});

		CourseOffering offering = offeringRepository.save(new CourseOffering(course, semester));
		return toListItem(offering, Coverage.EMPTY);
	}

	@Transactional(readOnly = true)
	public List<OfferingListItem> getOfferings(long semesterId, Long unitId, OfferingStatus status) {
		requireSemester(semesterId);
		List<CourseOffering> filtered = offeringRepository.findWithCourseBySemesterId(semesterId).stream()
				.filter(offering -> unitId == null
						|| offering.getCourse().getUnit().getId().equals(unitId))
				.filter(offering -> status == null || offering.getStatus() == status)
				.toList();
		if (filtered.isEmpty()) {
			return List.of();
		}
		Map<Long, Coverage> coverage = coverageByOfferingId(
				filtered.stream().map(CourseOffering::getId).toList());
		return filtered.stream()
				.map(offering -> toListItem(offering, coverage.getOrDefault(offering.getId(), Coverage.EMPTY)))
				.toList();
	}

	@Transactional(readOnly = true)
	public OfferingListItem getOffering(long id) {
		CourseOffering offering = requireOffering(id);
		return toListItem(offering, coverage(offering.getId()));
	}

	@Transactional
	public OfferingListItem updateStatus(long id, UpdateOfferingStatusRequest request) {
		CourseOffering offering = requireOffering(id);
		OfferingStatus current = offering.getStatus();
		OfferingStatus target = request.status();
		if (current == target) {
			throw new ApplicationException(ErrorCode.CONFLICT,
					"Offering " + id + " is already " + current + ".");
		}
		if (!ALLOWED_TRANSITIONS.get(current).contains(target)) {
			throw new ApplicationException(ErrorCode.CONFLICT,
					"Offering " + id + " cannot move from " + current + " to " + target
							+ "; the status changes one step at a time (PLANNED <-> OPEN <-> CLOSED).");
		}
		offering.setStatus(target);
		offeringRepository.saveAndFlush(offering);
		return toListItem(offering, coverage(offering.getId()));
	}

	private CourseOffering requireOffering(long id) {
		return offeringRepository.findWithCourseById(id)
				.orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND,
						"Offering " + id + " does not exist."));
	}

	private Semester requireSemester(long semesterId) {
		return semesterRepository.findById(semesterId)
				.orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND,
						"Semester " + semesterId + " does not exist."));
	}

	private Course requireActiveCourse(Long courseId) {
		Course course = courseRepository.findById(courseId)
				.orElseThrow(() -> ApplicationException.invalidField("courseId", "Exists",
						"course does not exist"));
		if (!course.isActive()) {
			throw ApplicationException.invalidField("courseId", "ActiveCourse", "course must be active");
		}
		return course;
	}

	private Coverage coverage(Long offeringId) {
		return coverageByOfferingId(List.of(offeringId)).getOrDefault(offeringId, Coverage.EMPTY);
	}

	/** Assignment cover per offering: one database round per query, not per offering. */
	private Map<Long, Coverage> coverageByOfferingId(Collection<Long> offeringIds) {
		Map<Long, List<ClassGroupRepository.GroupRow>> groupsByOffering = new HashMap<>();
		for (ClassGroupRepository.GroupRow row : classGroupRepository.findGroupRowsByOfferingIds(offeringIds)) {
			groupsByOffering.computeIfAbsent(row.getOfferingId(), key -> new ArrayList<>()).add(row);
		}
		Map<Long, BigDecimal> shareSums = new HashMap<>();
		for (TeachingAssignmentRepository.GroupShareRow row
				: assignmentRepository.sumSharesByOfferingIds(offeringIds, AssignmentStatus.CANCELLED)) {
			shareSums.put(row.getGroupId(), row.getShareSum());
		}

		Map<Long, Coverage> result = new HashMap<>();
		for (Map.Entry<Long, List<ClassGroupRepository.GroupRow>> entry : groupsByOffering.entrySet()) {
			result.put(entry.getKey(), coverOf(entry.getValue(), shareSums));
		}
		return result;
	}

	private Coverage coverOf(List<ClassGroupRepository.GroupRow> groups, Map<Long, BigDecimal> shareSums) {
		BigDecimal totalHours = ZERO_HOURS;
		BigDecimal assignedHours = ZERO_HOURS;
		long fullyAssigned = 0;
		for (ClassGroupRepository.GroupRow group : groups) {
			totalHours = totalHours.add(group.getHours());
			BigDecimal shareSum = shareSums.get(group.getGroupId());
			if (shareSum == null) {
				continue;
			}
			assignedHours = assignedHours.add(assignedHours(group.getHours(), shareSum));
			if (shareSum.compareTo(HUNDRED) >= 0) {
				fullyAssigned++;
			}
		}
		return new Coverage(groups.size(), fullyAssigned, assignedHours, totalHours);
	}

	private static BigDecimal assignedHours(BigDecimal hours, BigDecimal shareSum) {
		return hours.multiply(shareSum).divide(HUNDRED, 2, RoundingMode.HALF_UP);
	}

	private static OfferingListItem toListItem(CourseOffering offering, Coverage coverage) {
		return new OfferingListItem(offering.getId(), offering.getSemester().getId(),
				offering.getCourse().getId(), offering.getCourse().getCode(), offering.getCourse().getName(),
				offering.getStatus(), coverage.groupCount, coverage.fullyAssignedGroups,
				coverage.assignedHours, coverage.totalHours, offering.getVersion());
	}

	/** Assignment cover of one offering: counts and hours over all its groups. */
	private record Coverage(long groupCount, long fullyAssignedGroups, BigDecimal assignedHours,
			BigDecimal totalHours) {

		static final Coverage EMPTY = new Coverage(0, 0, ZERO_HOURS, ZERO_HOURS);
	}
}
