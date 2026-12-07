package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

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
import pl.pb.tas.teaching_allocation_system.models.enums.AssignmentStatus;
import pl.pb.tas.teaching_allocation_system.models.enums.Term;
import pl.pb.tas.teaching_allocation_system.models.enums.UnitType;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicDegreeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicYearRepository;
import pl.pb.tas.teaching_allocation_system.repositories.ClassGroupRepository;
import pl.pb.tas.teaching_allocation_system.repositories.ClassTypeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.CourseOfferingRepository;
import pl.pb.tas.teaching_allocation_system.repositories.CourseRepository;
import pl.pb.tas.teaching_allocation_system.repositories.OrganizationalUnitRepository;
import pl.pb.tas.teaching_allocation_system.repositories.SemesterRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Assignments against real PostgreSQL: the group lock query, the partial unique index
 * ux_teaching_assignments_active, the teacher-in-semester query and the acceptance
 * criteria of SF-43. Uses its own academic year 2039/2040, so the dev sample data
 * does not change the results. Requires Docker; without it the class is skipped.
 */
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class TeachingAssignmentServiceIntegrationTest {

	@Container
	@ServiceConnection
	static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:15-alpine");

	@Autowired private TeachingAssignmentService service;
	@Autowired private AcademicDegreeRepository degreeRepository;
	@Autowired private OrganizationalUnitRepository unitRepository;
	@Autowired private TeacherRepository teacherRepository;
	@Autowired private AcademicYearRepository yearRepository;
	@Autowired private SemesterRepository semesterRepository;
	@Autowired private CourseRepository courseRepository;
	@Autowired private CourseOfferingRepository offeringRepository;
	@Autowired private ClassTypeRepository classTypeRepository;
	@Autowired private ClassGroupRepository groupRepository;

	@PersistenceContext
	private EntityManager entityManager;

	private Semester semester;
	private Course course;
	private ClassGroup lab;
	private ClassGroup lecture;
	private Teacher anna;
	private Teacher bartosz;
	private Teacher celina;
	private Teacher masterOnly;

	@BeforeEach
	void setUp() {
		AcademicDegree master = degreeRepository.findByCode("MGR").orElseThrow();
		AcademicDegree doctor = degreeRepository.findByCode("DR").orElseThrow();
		OrganizationalUnit faculty = unitRepository.save(new OrganizationalUnit(UnitType.FACULTY, "Wydzial SF-43", null));

		AcademicYear year = yearRepository.save(
				new AcademicYear("2039/2040", LocalDate.of(2039, 10, 1), LocalDate.of(2040, 9, 30)));
		semester = semesterRepository.save(
				new Semester(year, Term.WINTER, LocalDate.of(2039, 10, 1), LocalDate.of(2040, 2, 14)));
		course = courseRepository.save(new Course(faculty, "SF43-BD", "Bazy danych (test)", new BigDecimal("5.0")));
		CourseOffering offering = offeringRepository.save(new CourseOffering(course, semester));
		ClassType labType = classTypeRepository.findByCode("LAB").orElseThrow();
		ClassType lectureType = classTypeRepository.findByCode("LECTURE").orElseThrow();
		lab = groupRepository.save(new ClassGroup(offering, labType, "L1", new BigDecimal("30.00")));
		lecture = groupRepository.save(new ClassGroup(offering, lectureType, "W1", new BigDecimal("15.00")));

		anna = teacherRepository.save(new Teacher(doctor, "Anna", "Przydzial-Test", "anna.sf43@test.example"));
		bartosz = teacherRepository.save(new Teacher(doctor, "Bartosz", "Przydzial-Test", "bartosz.sf43@test.example"));
		celina = teacherRepository.save(new Teacher(doctor, "Celina", "Przydzial-Test", "celina.sf43@test.example"));
		masterOnly = teacherRepository.save(new Teacher(master, "Marek", "Przydzial-Test", "marek.sf43@test.example"));
		flushAndClear();
	}

	@Test
	@DisplayName("50/50 and 30/70 splits pass; a third assignment above 100% gets 409")
	void splitsAndShareLimit() {
		assign(lab, anna, "50");
		assign(lab, bartosz, "50");
		assign(lecture, anna, "30");
		AssignmentItem seventy = assign(lecture, bartosz, "70");

		assertThat(seventy.assignedHours()).isEqualByComparingTo("10.50");
		assertConflict(() -> assign(lab, celina, "10"), "would sum to 110%");
	}

	@Test
	@DisplayName("Same teacher twice in a group is rejected by the unique index (409 via GlobalExceptionHandler)")
	void sameTeacherTwiceHitsUniqueIndex() {
		assign(lab, anna, "40");

		// Last statement of the test: after a constraint violation PostgreSQL aborts the transaction.
		assertThatThrownBy(() -> assign(lab, anna, "20"))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ux_teaching_assignments_active");
	}

	@Test
	@DisplayName("After cancelling, the same teacher can be assigned to the group again")
	void reassignAfterCancel() {
		AssignmentItem first = assign(lab, anna, "40");
		service.cancelAssignment(first.id());
		flushAndClear();

		AssignmentItem again = assign(lab, anna, "60");

		assertThat(again.status()).isEqualTo(AssignmentStatus.DRAFT);
		assertThat(service.getGroupAssignments(lab.getId()))
				.extracting(AssignmentItem::status)
				.containsExactly(AssignmentStatus.CANCELLED, AssignmentStatus.DRAFT);
	}

	@Test
	@DisplayName("Teacher with a master's degree for a course that requires a doctorate gets 409")
	void degreeTooLow() {
		Course loaded = courseRepository.findById(course.getId()).orElseThrow();
		loaded.setMinDegree(degreeRepository.findByCode("DR").orElseThrow());
		flushAndClear();

		assertConflict(() -> assign(lab, masterOnly, "50"), "requires at least the degree 'doktor'");
	}

	@Test
	@DisplayName("Inactive teacher gets 409")
	void inactiveTeacher() {
		teacherRepository.findById(celina.getId()).orElseThrow().setActive(false);
		flushAndClear();

		assertConflict(() -> assign(lab, celina, "50"), "inactive");
	}

	@Test
	@DisplayName("Approval at 80% gets 409; at 100% all DRAFT become APPROVED and are then read-only")
	void approveGroup() {
		AssignmentItem first = assign(lab, anna, "50");
		AssignmentItem second = assign(lab, bartosz, "30");
		flushAndClear();
		assertConflict(() -> service.approveGroup(lab.getId()), "sum to 80%");

		service.updateAssignment(second.id(), new UpdateAssignmentRequest(new BigDecimal("50"), second.version()));
		flushAndClear();
		List<AssignmentItem> approved = service.approveGroup(lab.getId());
		flushAndClear();

		assertThat(approved).extracting(AssignmentItem::status).containsOnly(AssignmentStatus.APPROVED);
		assertConflict(() -> service.cancelAssignment(first.id()), "Only DRAFT");
		AssignmentItem current = service.getAssignment(first.id());
		assertConflict(() -> service.updateAssignment(first.id(),
				new UpdateAssignmentRequest(BigDecimal.TEN, current.version())), "Only DRAFT");
	}

	@Test
	@DisplayName("Edit with an old version gets 409")
	void staleVersion() {
		AssignmentItem created = assign(lab, anna, "50");
		flushAndClear();
		service.updateAssignment(created.id(), new UpdateAssignmentRequest(new BigDecimal("40"), created.version()));
		flushAndClear();

		assertConflict(() -> service.updateAssignment(created.id(),
				new UpdateAssignmentRequest(new BigDecimal("30"), created.version())), "changed by someone else");
	}

	@Test
	@DisplayName("Teacher list in a semester: DRAFT and APPROVED with course, class type and hours; no CANCELLED")
	void teacherAssignmentsInSemester() {
		assign(lab, anna, "50");
		AssignmentItem cancelled = assign(lecture, anna, "100");
		service.cancelAssignment(cancelled.id());
		flushAndClear();

		List<AssignmentItem> items = service.getTeacherAssignments(anna.getId(), semester.getId());

		assertThat(items).singleElement().satisfies(item -> {
			assertThat(item.courseCode()).isEqualTo("SF43-BD");
			assertThat(item.classTypeCode()).isEqualTo("LAB");
			assertThat(item.groupCode()).isEqualTo("L1");
			assertThat(item.groupHours()).isEqualByComparingTo("30.00");
			assertThat(item.assignedHours()).isEqualByComparingTo("15.00");
		});
	}

	private AssignmentItem assign(ClassGroup group, Teacher teacher, String share) {
		AssignmentItem item = service.createAssignment(group.getId(),
				new CreateAssignmentRequest(teacher.getId(), new BigDecimal(share)));
		flushAndClear();
		return item;
	}

	private static void assertConflict(ThrowingCallable call, String message) {
		assertThatThrownBy(call)
				.isInstanceOf(ApplicationException.class)
				.hasMessageContaining(message)
				.extracting("errorCode").isEqualTo(ErrorCode.CONFLICT);
	}

	private void flushAndClear() {
		entityManager.flush();
		entityManager.clear();
	}
}
