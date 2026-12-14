package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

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
import static pl.pb.tas.teaching_allocation_system.TestHelper.assertConflict;
import static pl.pb.tas.teaching_allocation_system.TestHelper.nextId;
import static pl.pb.tas.teaching_allocation_system.TestHelper.setVersion;
import static pl.pb.tas.teaching_allocation_system.TestHelper.withId;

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
				withId(a, nextId());
				setVersion(a, 0L);
			}
			return a;
		});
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
	@DisplayName("Editing a DRAFT share counts the other shares only")
	void editDraftShare() {
		TeachingAssignment edited = existing(teacher(1L, doctor), "50.00", AssignmentStatus.DRAFT);
		existing(teacher(2L, doctor), "50.00", AssignmentStatus.DRAFT);
		givenLoadable(edited);

		AssignmentItem updated = service.updateAssignment(edited.getId(), new UpdateAssignmentRequest(new BigDecimal("30.00"), 0L));
		assertThat(updated.sharePercent()).isEqualByComparingTo("30.00");
		assertConflict(() -> service.updateAssignment(edited.getId(), new UpdateAssignmentRequest(new BigDecimal("60.00"), 0L)),
				"would sum to 110%");
		verify(classGroupRepository, atLeast(2)).findForUpdateById(GROUP_ID);
	}

	@Test
	@DisplayName("Approving a group without any DRAFT assignment gives 409 (nothing to approve)")
	void approveAlreadyApprovedGroup() {
		existing(teacher(1L, doctor), "100.00", AssignmentStatus.APPROVED);

		assertConflict(() -> service.approveGroup(GROUP_ID), "no DRAFT assignments to approve");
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
		TeachingAssignment assignment = withId(new TeachingAssignment(group, teacher, new BigDecimal(share)), nextId());
		assignment.setStatus(status);
		setVersion(assignment, 0L);
		groupAssignments.add(assignment);
		return assignment;
	}

	private void givenLoadable(TeachingAssignment assignment) {
		when(assignmentRepository.findClassGroupIdById(assignment.getId())).thenReturn(Optional.of(GROUP_ID));
		when(assignmentRepository.findWithDetailsById(assignment.getId())).thenReturn(Optional.of(assignment));
	}
}
