package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.AssignmentItem;
import pl.pb.tas.teaching_allocation_system.models.CreateAssignmentRequest;
import pl.pb.tas.teaching_allocation_system.models.UpdateAssignmentRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicDegree;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicYear;
import pl.pb.tas.teaching_allocation_system.models.entities.ClassGroup;
import pl.pb.tas.teaching_allocation_system.models.entities.ClassType;
import pl.pb.tas.teaching_allocation_system.models.entities.Course;
import pl.pb.tas.teaching_allocation_system.models.entities.CourseOffering;
import pl.pb.tas.teaching_allocation_system.models.entities.OrganizationalUnit;
import pl.pb.tas.teaching_allocation_system.models.entities.Semester;
import pl.pb.tas.teaching_allocation_system.models.entities.Teacher;
import pl.pb.tas.teaching_allocation_system.models.entities.TeachingAssignment;
import pl.pb.tas.teaching_allocation_system.models.enums.AssignmentStatus;
import pl.pb.tas.teaching_allocation_system.models.enums.OfferingStatus;
import pl.pb.tas.teaching_allocation_system.models.enums.Term;
import pl.pb.tas.teaching_allocation_system.models.enums.UnitType;
import pl.pb.tas.teaching_allocation_system.repositories.ClassGroupRepository;
import pl.pb.tas.teaching_allocation_system.repositories.SemesterRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeachingAssignmentRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeachingAssignmentServiceTest {

	private static final long GROUP_ID = 11L;

	private final TeachingAssignmentRepository assignmentRepository = mock(TeachingAssignmentRepository.class);
	private final ClassGroupRepository classGroupRepository = mock(ClassGroupRepository.class);
	private final TeacherRepository teacherRepository = mock(TeacherRepository.class);
	private final SemesterRepository semesterRepository = mock(SemesterRepository.class);
	private final TeachingAssignmentService service = new TeachingAssignmentService(
			assignmentRepository, classGroupRepository, teacherRepository, semesterRepository);

	private final AcademicDegree master = new AcademicDegree("MGR", "magister", 10);
	private final AcademicDegree doctor = new AcademicDegree("DR", "doktor", 20);

	private Course course;
	private CourseOffering offering;
	private ClassGroup group;
	/** Assignments "in the database" of the group. */
	private final List<TeachingAssignment> groupAssignments = new ArrayList<>();

	@BeforeEach
	void setUp() {
		OrganizationalUnit unit = new OrganizationalUnit(UnitType.FACULTY, "Wydzial", null);
		AcademicYear year = new AcademicYear("2026/2027", LocalDate.of(2026, 10, 1), LocalDate.of(2027, 9, 30));
		Semester winter = new Semester(year, Term.WINTER, LocalDate.of(2026, 10, 1), LocalDate.of(2027, 2, 14));
		course = new Course(unit, "INF-BD", "Bazy danych", new BigDecimal("5.0"));
		offering = withId(new CourseOffering(course, winter), 3L);
		group = withId(new ClassGroup(offering, new ClassType("LAB", "laboratorium", BigDecimal.ONE), "L1",
				new BigDecimal("30.00")), GROUP_ID);

		when(classGroupRepository.findForUpdateById(GROUP_ID)).thenReturn(Optional.of(group));
		when(assignmentRepository.findByClassGroupId(GROUP_ID)).thenReturn(groupAssignments);
		when(assignmentRepository.saveAndFlush(any(TeachingAssignment.class))).thenAnswer(inv -> {
			TeachingAssignment a = inv.getArgument(0);
			if (a.getId() == null) {
				withId(a, 100L + groupAssignments.size());
				ReflectionTestUtils.setField(a, "version", 0L);
			}
			return a;
		});
	}

	@Test
	@DisplayName("50/50 split is accepted and the group row is locked first; assigned hours = 30 x 50%")
	void halfAndHalfSplit() {
		existing(teacher(1L, doctor), "50.00", AssignmentStatus.DRAFT);
		teacher(2L, doctor);

		AssignmentItem created = service.createAssignment(GROUP_ID, new CreateAssignmentRequest(2L, new BigDecimal("50.00")));

		verify(classGroupRepository).findForUpdateById(GROUP_ID);
		assertThat(created.status()).isEqualTo(AssignmentStatus.DRAFT);
		assertThat(created.assignedHours()).isEqualByComparingTo("15.00");
		assertThat(created.courseCode()).isEqualTo("INF-BD");
		assertThat(created.groupCode()).isEqualTo("L1");
	}

	@Test
	@DisplayName("A share that would take the group above 100% gives 409; cancelled shares do not count")
	void shareAbove100IsConflict() {
		existing(teacher(1L, doctor), "30.00", AssignmentStatus.DRAFT);
		existing(teacher(2L, doctor), "70.00", AssignmentStatus.APPROVED);
		existing(teacher(3L, doctor), "40.00", AssignmentStatus.CANCELLED);
		teacher(4L, doctor);

		assertConflict(() -> service.createAssignment(GROUP_ID, new CreateAssignmentRequest(4L, new BigDecimal("10.00"))),
				"would sum to 110%");
		verify(assignmentRepository, never()).saveAndFlush(any(TeachingAssignment.class));
	}

	@Test
	@DisplayName("Inactive teacher gives 409")
	void inactiveTeacherIsConflict() {
		teacher(1L, doctor).setActive(false);

		assertConflict(() -> service.createAssignment(GROUP_ID, new CreateAssignmentRequest(1L, new BigDecimal("50.00"))),
				"inactive");
	}

	@Test
	@DisplayName("Master's degree for a course that requires a doctorate gives 409 naming the required degree")
	void degreeBelowMinimumIsConflict() {
		course.setMinDegree(doctor);
		teacher(1L, master);
		teacher(2L, doctor);

		assertConflict(() -> service.createAssignment(GROUP_ID, new CreateAssignmentRequest(1L, new BigDecimal("50.00"))),
				"requires at least the degree 'doktor'");
		assertThat(service.createAssignment(GROUP_ID, new CreateAssignmentRequest(2L, new BigDecimal("50.00"))).teacherId())
				.isEqualTo(2L);
	}

	@Test
	@DisplayName("Unknown teacher gives 400 on the teacherId field; unknown group gives 404")
	void unknownTeacherOrGroup() {
		when(teacherRepository.findWithDegreeById(99L)).thenReturn(Optional.empty());
		when(classGroupRepository.findForUpdateById(99L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.createAssignment(GROUP_ID, new CreateAssignmentRequest(99L, BigDecimal.TEN)))
				.isInstanceOf(ApplicationException.class)
				.extracting("errorCode").isEqualTo(ErrorCode.VALIDATION_ERROR);
		assertThatThrownBy(() -> service.createAssignment(99L, new CreateAssignmentRequest(1L, BigDecimal.TEN)))
				.isInstanceOf(ApplicationException.class)
				.extracting("errorCode").isEqualTo(ErrorCode.NOT_FOUND);
	}

	@Test
	@DisplayName("Editing a DRAFT share counts the other shares only; stale version gives 409")
	void editDraftShare() {
		TeachingAssignment edited = existing(teacher(1L, doctor), "50.00", AssignmentStatus.DRAFT);
		existing(teacher(2L, doctor), "50.00", AssignmentStatus.DRAFT);
		givenLoadable(edited);

		assertConflict(() -> service.updateAssignment(edited.getId(), new UpdateAssignmentRequest(new BigDecimal("40.00"), 5L)),
				"changed by someone else");

		AssignmentItem updated = service.updateAssignment(edited.getId(), new UpdateAssignmentRequest(new BigDecimal("30.00"), 0L));
		assertThat(updated.sharePercent()).isEqualByComparingTo("30.00");
		assertConflict(() -> service.updateAssignment(edited.getId(), new UpdateAssignmentRequest(new BigDecimal("60.00"), 0L)),
				"would sum to 110%");
		verify(classGroupRepository, atLeast(3)).findForUpdateById(GROUP_ID);
	}

	@Test
	@DisplayName("Editing or cancelling an APPROVED assignment gives 409")
	void approvedIsReadOnly() {
		TeachingAssignment approved = existing(teacher(1L, doctor), "100.00", AssignmentStatus.APPROVED);
		givenLoadable(approved);

		assertConflict(() -> service.updateAssignment(approved.getId(), new UpdateAssignmentRequest(BigDecimal.TEN, 0L)),
				"Only DRAFT");
		assertConflict(() -> service.cancelAssignment(approved.getId()), "Only DRAFT");
	}

	@Test
	@DisplayName("Cancelling a DRAFT locks the group and sets CANCELLED")
	void cancelDraft() {
		TeachingAssignment draft = existing(teacher(1L, doctor), "50.00", AssignmentStatus.DRAFT);
		givenLoadable(draft);

		assertThat(service.cancelAssignment(draft.getId()).status()).isEqualTo(AssignmentStatus.CANCELLED);
		verify(classGroupRepository).findForUpdateById(GROUP_ID);
	}

	@Test
	@DisplayName("Approval with 80% gives 409; with 100% every DRAFT becomes APPROVED")
	void approveRequiresExactly100() {
		TeachingAssignment first = existing(teacher(1L, doctor), "50.00", AssignmentStatus.DRAFT);
		TeachingAssignment second = existing(teacher(2L, doctor), "30.00", AssignmentStatus.DRAFT);
		when(assignmentRepository.findWithDetailsByClassGroupIdOrderByIdAsc(GROUP_ID)).thenReturn(groupAssignments);

		assertConflict(() -> service.approveGroup(GROUP_ID), "sum to 80%");
		assertThat(first.getStatus()).isEqualTo(AssignmentStatus.DRAFT);

		second.setSharePercent(new BigDecimal("50.00"));
		List<AssignmentItem> approved = service.approveGroup(GROUP_ID);
		assertThat(approved).extracting(AssignmentItem::status)
				.containsOnly(AssignmentStatus.APPROVED);
	}

	@Test
	@DisplayName("Approving a group that is already fully approved returns it unchanged")
	void approveAlreadyApprovedGroup() {
		existing(teacher(1L, doctor), "100.00", AssignmentStatus.APPROVED);
		when(assignmentRepository.findWithDetailsByClassGroupIdOrderByIdAsc(GROUP_ID)).thenReturn(groupAssignments);

		assertThat(service.approveGroup(GROUP_ID)).hasSize(1);
	}

	@Test
	@DisplayName("CLOSED offering: add, edit, cancel and approve all give 409")
	void closedOfferingIsReadOnly() {
		TeachingAssignment draft = existing(teacher(1L, doctor), "50.00", AssignmentStatus.DRAFT);
		givenLoadable(draft);
		teacher(2L, doctor);
		offering.setStatus(OfferingStatus.CLOSED);

		assertConflict(() -> service.createAssignment(GROUP_ID, new CreateAssignmentRequest(2L, BigDecimal.TEN)), "closed");
		assertConflict(() -> service.updateAssignment(draft.getId(), new UpdateAssignmentRequest(BigDecimal.TEN, 0L)), "closed");
		assertConflict(() -> service.cancelAssignment(draft.getId()), "closed");
		assertConflict(() -> service.approveGroup(GROUP_ID), "closed");
		verify(assignmentRepository, never()).saveAndFlush(any(TeachingAssignment.class));
	}

	@Test
	@DisplayName("Teacher list in a semester leaves out CANCELLED; unknown semester gives 404")
	void teacherAssignmentsInSemester() {
		TeachingAssignment draft = existing(teacher(1L, doctor), "50.00", AssignmentStatus.DRAFT);
		when(teacherRepository.existsById(1L)).thenReturn(true);
		when(semesterRepository.existsById(5L)).thenReturn(true);
		when(semesterRepository.existsById(99L)).thenReturn(false);
		when(assignmentRepository.findByTeacherAndSemester(1L, 5L, AssignmentStatus.CANCELLED))
				.thenReturn(List.of(draft));

		assertThat(service.getTeacherAssignments(1L, 5L)).hasSize(1);
		assertThatThrownBy(() -> service.getTeacherAssignments(1L, 99L))
				.extracting("errorCode").isEqualTo(ErrorCode.NOT_FOUND);
	}

	private Teacher teacher(Long id, AcademicDegree degree) {
		Teacher teacher = withId(new Teacher(degree, "Jan" + id, "Kowalski", "t" + id + "@pb.edu.pl"), id);
		when(teacherRepository.findWithDegreeById(id)).thenReturn(Optional.of(teacher));
		return teacher;
	}

	private TeachingAssignment existing(Teacher teacher, String share, AssignmentStatus status) {
		TeachingAssignment assignment = withId(new TeachingAssignment(group, teacher, new BigDecimal(share)),
				50L + groupAssignments.size());
		assignment.setStatus(status);
		ReflectionTestUtils.setField(assignment, "version", 0L);
		groupAssignments.add(assignment);
		return assignment;
	}

	private void givenLoadable(TeachingAssignment assignment) {
		when(assignmentRepository.findClassGroupIdById(assignment.getId())).thenReturn(Optional.of(GROUP_ID));
		when(assignmentRepository.findWithDetailsById(assignment.getId())).thenReturn(Optional.of(assignment));
	}

	private static void assertConflict(ThrowingCallable call, String message) {
		assertThatThrownBy(call)
				.isInstanceOf(ApplicationException.class)
				.hasMessageContaining(message)
				.extracting("errorCode").isEqualTo(ErrorCode.CONFLICT);
	}

	private static <T> T withId(T entity, Long id) {
		ReflectionTestUtils.setField(entity, "id", id);
		return entity;
	}
}
