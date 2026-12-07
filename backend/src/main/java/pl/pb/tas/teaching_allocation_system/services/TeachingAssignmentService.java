package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.AssignmentItem;
import pl.pb.tas.teaching_allocation_system.models.CreateAssignmentRequest;
import pl.pb.tas.teaching_allocation_system.models.UpdateAssignmentRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicDegree;
import pl.pb.tas.teaching_allocation_system.models.entities.ClassGroup;
import pl.pb.tas.teaching_allocation_system.models.entities.Course;
import pl.pb.tas.teaching_allocation_system.models.entities.Teacher;
import pl.pb.tas.teaching_allocation_system.models.entities.TeachingAssignment;
import pl.pb.tas.teaching_allocation_system.models.enums.AssignmentStatus;
import pl.pb.tas.teaching_allocation_system.models.enums.OfferingStatus;
import pl.pb.tas.teaching_allocation_system.repositories.ClassGroupRepository;
import pl.pb.tas.teaching_allocation_system.repositories.SemesterRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeachingAssignmentRepository;

/**
 * Teaching assignments of class groups with percentage shares (SF-43).
 *
 * <p>Every change of a group's assignments (add, edit, cancel, approve) first locks the
 * group row (SELECT ... FOR UPDATE), so the share sum is checked and changed by one
 * transaction at a time. Assignments of a CLOSED offering are read-only.</p>
 *
 * <p>A second non-cancelled assignment of the same teacher in a group is rejected by the
 * unique index ux_teaching_assignments_active and a concurrent change by @Version; both
 * reach GlobalExceptionHandler, which returns 409 CONFLICT.</p>
 */
@Service
@Transactional(readOnly = true)
public class TeachingAssignmentService {

	private static final BigDecimal HUNDRED = new BigDecimal("100");

	private final TeachingAssignmentRepository assignmentRepository;
	private final ClassGroupRepository classGroupRepository;
	private final TeacherRepository teacherRepository;
	private final SemesterRepository semesterRepository;

	public TeachingAssignmentService(TeachingAssignmentRepository assignmentRepository,
			ClassGroupRepository classGroupRepository,
			TeacherRepository teacherRepository,
			SemesterRepository semesterRepository) {
		this.assignmentRepository = assignmentRepository;
		this.classGroupRepository = classGroupRepository;
		this.teacherRepository = teacherRepository;
		this.semesterRepository = semesterRepository;
	}

	@Transactional
	public AssignmentItem createAssignment(long groupId, CreateAssignmentRequest request) {
		ClassGroup group = lockGroup(groupId);
		assertOfferingOpen(group);
		Teacher teacher = teacherRepository.findWithDegreeById(request.teacherId())
				.orElseThrow(() -> ApplicationException.invalidField("teacherId", "Exists",
						"teacher does not exist"));
		if (!teacher.isActive()) {
			throw new ApplicationException(ErrorCode.CONFLICT,
					"Teacher " + teacher.getId() + " is inactive and cannot be assigned.");
		}
		assertDegree(teacher, group.getOffering().getCourse());

		List<TeachingAssignment> current = assignmentRepository.findByClassGroupId(groupId);
		assertShareFits(activeShareSum(current, null).add(request.sharePercent()));

		// A second non-cancelled assignment of the same teacher violates the unique index
		// ux_teaching_assignments_active; GlobalExceptionHandler maps that to 409 CONFLICT.
		TeachingAssignment saved = assignmentRepository.saveAndFlush(
				new TeachingAssignment(group, teacher, request.sharePercent()));
		return toItem(saved);
	}

	@Transactional
	public AssignmentItem updateAssignment(long id, UpdateAssignmentRequest request) {
		TeachingAssignment assignment = lockGroupAndLoad(id);
		assertOfferingOpen(assignment.getClassGroup());
		if (!assignment.getVersion().equals(request.version())) {
			throw new ApplicationException(ErrorCode.CONFLICT,
					"The assignment was changed by someone else. Reload it and try again.");
		}
		assertDraft(assignment, "edited");

		List<TeachingAssignment> current = assignmentRepository.findByClassGroupId(assignment.getClassGroup().getId());
		assertShareFits(activeShareSum(current, assignment.getId()).add(request.sharePercent()));

		assignment.setSharePercent(request.sharePercent());
		return toItem(assignmentRepository.saveAndFlush(assignment));
	}

	@Transactional
	public AssignmentItem cancelAssignment(long id) {
		TeachingAssignment assignment = lockGroupAndLoad(id);
		assertOfferingOpen(assignment.getClassGroup());
		assertDraft(assignment, "cancelled");

		assignment.setStatus(AssignmentStatus.CANCELLED);
		return toItem(assignmentRepository.saveAndFlush(assignment));
	}

	/**
	 * Moves all DRAFT assignments of the group to APPROVED when the shares sum to exactly 100.
	 * A group without any DRAFT assignment gives 409 (nothing to approve).
	 */
	@Transactional
	public List<AssignmentItem> approveGroup(long groupId) {
		ClassGroup group = lockGroup(groupId);
		assertOfferingOpen(group);

		List<TeachingAssignment> current = assignmentRepository.findByClassGroupId(groupId);
		BigDecimal sum = activeShareSum(current, null);
		if (sum.compareTo(HUNDRED) != 0) {
			throw new ApplicationException(ErrorCode.CONFLICT,
					"The shares of group " + group.getGroupCode() + " sum to " + sum.stripTrailingZeros().toPlainString()
							+ "%; approval requires exactly 100%.");
		}
		List<TeachingAssignment> drafts = current.stream()
				.filter(a -> a.getStatus() == AssignmentStatus.DRAFT)
				.toList();
		if (drafts.isEmpty()) {
			throw new ApplicationException(ErrorCode.CONFLICT,
					"Group " + group.getGroupCode() + " has no DRAFT assignments to approve.");
		}
		drafts.forEach(a -> a.setStatus(AssignmentStatus.APPROVED));
		assignmentRepository.flush();
		return groupItems(groupId);
	}

	public AssignmentItem getAssignment(long id) {
		return assignmentRepository.findWithDetailsById(id)
				.map(TeachingAssignmentService::toItem)
				.orElseThrow(() -> assignmentNotFound(id));
	}

	/** All assignments of the group, CANCELLED included, so the history stays visible. */
	public List<AssignmentItem> getGroupAssignments(long groupId) {
		if (!classGroupRepository.existsById(groupId)) {
			throw groupNotFound(groupId);
		}
		return groupItems(groupId);
	}

	/** DRAFT and APPROVED assignments of a teacher in a semester; CANCELLED ones are not the teacher's classes. */
	public List<AssignmentItem> getTeacherAssignments(long teacherId, long semesterId) {
		if (!teacherRepository.existsById(teacherId)) {
			throw new ApplicationException(ErrorCode.NOT_FOUND, "Teacher " + teacherId + " does not exist.");
		}
		if (!semesterRepository.existsById(semesterId)) {
			throw new ApplicationException(ErrorCode.NOT_FOUND, "Semester " + semesterId + " does not exist.");
		}
		return assignmentRepository.findByTeacherAndSemester(teacherId, semesterId, AssignmentStatus.CANCELLED)
				.stream()
				.map(TeachingAssignmentService::toItem)
				.toList();
	}

	private ClassGroup lockGroup(long groupId) {
		return classGroupRepository.findForUpdateById(groupId)
				.orElseThrow(() -> groupNotFound(groupId));
	}

	/** Locks the assignment's group first, then reads the assignment, so it reflects committed changes. */
	private TeachingAssignment lockGroupAndLoad(long assignmentId) {
		Long groupId = assignmentRepository.findClassGroupIdById(assignmentId)
				.orElseThrow(() -> assignmentNotFound(assignmentId));
		lockGroup(groupId);
		return assignmentRepository.findWithDetailsById(assignmentId)
				.orElseThrow(() -> assignmentNotFound(assignmentId));
	}

	private List<AssignmentItem> groupItems(long groupId) {
		return assignmentRepository.findWithDetailsByClassGroupIdOrderByIdAsc(groupId).stream()
				.map(TeachingAssignmentService::toItem)
				.toList();
	}

	private static void assertOfferingOpen(ClassGroup group) {
		if (group.getOffering().getStatus() == OfferingStatus.CLOSED) {
			throw new ApplicationException(ErrorCode.CONFLICT,
					"The offering of group " + group.getGroupCode() + " is closed; its assignments are read-only. "
							+ "Reopen the offering to change them.");
		}
	}

	private static void assertDegree(Teacher teacher, Course course) {
		AcademicDegree required = course.getMinDegree();
		if (required == null) {
			return;
		}
		AcademicDegree held = teacher.getAcademicDegree();
		if (held.getRankOrder() < required.getRankOrder()) {
			throw new ApplicationException(ErrorCode.CONFLICT,
					"Course " + course.getCode() + " requires at least the degree '" + required.getName()
							+ "'; the teacher has '" + held.getName() + "'.");
		}
	}

	private static void assertDraft(TeachingAssignment assignment, String action) {
		if (assignment.getStatus() != AssignmentStatus.DRAFT) {
			throw new ApplicationException(ErrorCode.CONFLICT,
					"Only DRAFT assignments can be " + action + "; this one is " + assignment.getStatus() + ".");
		}
	}

	private static void assertShareFits(BigDecimal newSum) {
		if (newSum.compareTo(HUNDRED) > 0) {
			throw new ApplicationException(ErrorCode.CONFLICT,
					"The shares of the group would sum to " + newSum.stripTrailingZeros().toPlainString()
							+ "%; the limit is 100%.");
		}
	}

	/** Sum of DRAFT and APPROVED shares, optionally without one assignment (the one being edited). */
	private static BigDecimal activeShareSum(List<TeachingAssignment> assignments, Long excludedId) {
		return assignments.stream()
				.filter(TeachingAssignmentService::isActive)
				.filter(a -> excludedId == null || !excludedId.equals(a.getId()))
				.map(TeachingAssignment::getSharePercent)
				.reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	private static boolean isActive(TeachingAssignment assignment) {
		return assignment.getStatus() != AssignmentStatus.CANCELLED;
	}

	private static ApplicationException groupNotFound(long id) {
		return new ApplicationException(ErrorCode.NOT_FOUND, "Class group " + id + " does not exist.");
	}

	private static ApplicationException assignmentNotFound(long id) {
		return new ApplicationException(ErrorCode.NOT_FOUND, "Assignment " + id + " does not exist.");
	}

	private static AssignmentItem toItem(TeachingAssignment a) {
		ClassGroup group = a.getClassGroup();
		Course course = group.getOffering().getCourse();
		return new AssignmentItem(
				a.getId(),
				group.getId(),
				a.getTeacher().getId(),
				a.getTeacher().getFirstName(),
				a.getTeacher().getLastName(),
				group.getOffering().getId(),
				course.getCode(),
				course.getName(),
				group.getClassType().getCode(),
				group.getClassType().getName(),
				group.getGroupCode(),
				group.getHours(),
				a.getSharePercent(),
				a.assignedHours(),
				a.getStatus(),
				a.getVersion());
	}
}
