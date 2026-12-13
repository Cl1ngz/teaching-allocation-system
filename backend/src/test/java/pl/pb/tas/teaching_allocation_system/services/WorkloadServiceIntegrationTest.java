package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import pl.pb.tas.teaching_allocation_system.models.PageResponse;
import pl.pb.tas.teaching_allocation_system.models.TeacherWorkloadListItem;
import pl.pb.tas.teaching_allocation_system.models.TeacherWorkloadResponse;
import pl.pb.tas.teaching_allocation_system.models.WorkloadAssignmentItem;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicDegree;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicYear;
import pl.pb.tas.teaching_allocation_system.models.entities.ClassGroup;
import pl.pb.tas.teaching_allocation_system.models.entities.ClassType;
import pl.pb.tas.teaching_allocation_system.models.entities.Course;
import pl.pb.tas.teaching_allocation_system.models.entities.CourseOffering;
import pl.pb.tas.teaching_allocation_system.models.entities.Employment;
import pl.pb.tas.teaching_allocation_system.models.entities.OrganizationalUnit;
import pl.pb.tas.teaching_allocation_system.models.entities.Position;
import pl.pb.tas.teaching_allocation_system.models.entities.Semester;
import pl.pb.tas.teaching_allocation_system.models.entities.Teacher;
import pl.pb.tas.teaching_allocation_system.models.entities.TeacherPensum;
import pl.pb.tas.teaching_allocation_system.models.entities.TeachingAssignment;
import pl.pb.tas.teaching_allocation_system.models.enums.AssignmentStatus;
import pl.pb.tas.teaching_allocation_system.models.enums.EmployeeGroup;
import pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType;
import pl.pb.tas.teaching_allocation_system.models.enums.Term;
import pl.pb.tas.teaching_allocation_system.models.enums.UnitType;
import pl.pb.tas.teaching_allocation_system.models.enums.WorkloadStatus;
import pl.pb.tas.teaching_allocation_system.models.enums.WorkloadVariant;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicDegreeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicYearRepository;
import pl.pb.tas.teaching_allocation_system.repositories.ClassGroupRepository;
import pl.pb.tas.teaching_allocation_system.repositories.ClassTypeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.CourseOfferingRepository;
import pl.pb.tas.teaching_allocation_system.repositories.CourseRepository;
import pl.pb.tas.teaching_allocation_system.repositories.EmploymentRepository;
import pl.pb.tas.teaching_allocation_system.repositories.OrganizationalUnitRepository;
import pl.pb.tas.teaching_allocation_system.repositories.PositionRepository;
import pl.pb.tas.teaching_allocation_system.repositories.SemesterRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherPensumRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeachingAssignmentRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static pl.pb.tas.teaching_allocation_system.TestHelper.flushAndClear;

/**
 * Workload against real PostgreSQL: the aggregating list query (WorkloadRepository) and
 * the per-teacher view must give the same numbers. Own academic year 2038/2039 and own
 * unit; the list is always filtered by that unit, so the dev sample data does not change
 * the results. Requires Docker; without it the class is skipped.
 */
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class WorkloadServiceIntegrationTest {

	@Container
	@ServiceConnection
	static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:15-alpine");

	@TestConfiguration
	static class FixedClockConfig {

		@Bean
		@Primary
		Clock fixedClock() {
			return Clock.fixed(Instant.parse("2038-11-02T10:00:00Z"), ZoneOffset.UTC);
		}
	}

	@Autowired private WorkloadService workloadService;
	@Autowired private AcademicDegreeRepository degreeRepository;
	@Autowired private PositionRepository positionRepository;
	@Autowired private OrganizationalUnitRepository unitRepository;
	@Autowired private TeacherRepository teacherRepository;
	@Autowired private EmploymentRepository employmentRepository;
	@Autowired private AcademicYearRepository yearRepository;
	@Autowired private SemesterRepository semesterRepository;
	@Autowired private CourseRepository courseRepository;
	@Autowired private CourseOfferingRepository offeringRepository;
	@Autowired private ClassTypeRepository classTypeRepository;
	@Autowired private ClassGroupRepository groupRepository;
	@Autowired private TeachingAssignmentRepository assignmentRepository;
	@Autowired private TeacherPensumRepository pensumRepository;

	@PersistenceContext
	private EntityManager entityManager;

	private AcademicYear year;
	private OrganizationalUnit unit;
	private ClassType lectureType;
	private Teacher anna;
	private Teacher bartosz;
	private Teacher celina;
	private Teacher dawid;

	/**
	 * Anna: APPROVED 50% of a 30 h winter lecture + APPROVED 100% of a 20 h summer lab; pensum 30 -> OVER.
	 * Bartosz: DRAFT 100% of a 40 h winter lab only; pensum 40 -> approved UNDER, planned MET.
	 * Celina: one CANCELLED assignment only; pensum 240 -> 0 h, UNDER.
	 * Dawid: inactive, APPROVED 50% of the winter lecture, no pensum -> listed with NO_PENSUM.
	 * Ewa: inactive without assignments -> not listed.
	 */
	@BeforeEach
	void setUp() {
		AcademicDegree doctor = degreeRepository.findByCode("DR").orElseThrow();
		Position adjunct = positionRepository.findByCode("ADIUNKT").orElseThrow();
		unit = unitRepository.save(new OrganizationalUnit(UnitType.FACULTY, "Wydzial SF-44", null));

		year = yearRepository.save(new AcademicYear("2038/2039", LocalDate.of(2038, 10, 1), LocalDate.of(2039, 9, 30)));
		Semester winter = semesterRepository.save(
				new Semester(year, Term.WINTER, LocalDate.of(2038, 10, 1), LocalDate.of(2039, 2, 14)));
		Semester summer = semesterRepository.save(
				new Semester(year, Term.SUMMER, LocalDate.of(2039, 2, 15), LocalDate.of(2039, 9, 30)));
		Course course = courseRepository.save(new Course(unit, "SF44-ALG", "Algorytmy (test)", new BigDecimal("5.0")));
		CourseOffering winterOffering = offeringRepository.save(new CourseOffering(course, winter));
		CourseOffering summerOffering = offeringRepository.save(new CourseOffering(course, summer));
		lectureType = classTypeRepository.save(new ClassType("SF44-LEC", "wykład (test)", new BigDecimal("1.00")));
		ClassType labType = classTypeRepository.save(new ClassType("SF44-LAB", "laboratorium (test)", new BigDecimal("1.00")));
		ClassGroup winterLecture = groupRepository.save(new ClassGroup(winterOffering, lectureType, "W1", new BigDecimal("30.00")));
		ClassGroup winterLab = groupRepository.save(new ClassGroup(winterOffering, labType, "L1", new BigDecimal("40.00")));
		ClassGroup summerLab = groupRepository.save(new ClassGroup(summerOffering, labType, "L2", new BigDecimal("20.00")));

		anna = teacher(doctor, adjunct, "Anna", true);
		bartosz = teacher(doctor, adjunct, "Bartosz", true);
		celina = teacher(doctor, adjunct, "Celina", true);
		dawid = teacher(doctor, adjunct, "Dawid", false);
		teacher(doctor, adjunct, "Ewa", false);

		assign(winterLecture, anna, "50", AssignmentStatus.APPROVED);
		assign(summerLab, anna, "100", AssignmentStatus.APPROVED);
		assign(winterLab, bartosz, "100", AssignmentStatus.DRAFT);
		assign(winterLab, celina, "50", AssignmentStatus.CANCELLED);
		assign(winterLecture, dawid, "50", AssignmentStatus.APPROVED);

		pensum(anna, "30.00");
		pensum(bartosz, "40.00");
		pensum(celina, "240.00");
		flushAndClear(entityManager);
	}

	@Test
	@DisplayName("List of the unit: active teachers and inactive ones with assignments, in a fixed order, with both statuses")
	void listOfUnit() {
		PageResponse<TeacherWorkloadListItem> page = list(null, null, 0, 20);

		assertThat(page.totalElements()).isEqualTo(4);
		assertThat(page.content()).extracting(TeacherWorkloadListItem::firstName)
				.containsExactly("Anna", "Bartosz", "Celina", "Dawid");

		TeacherWorkloadListItem annaRow = page.content().get(0);
		assertThat(annaRow.unitName()).isEqualTo("Wydzial SF-44");
		assertThat(annaRow.approved().hours().winter()).isEqualByComparingTo("15.00");
		assertThat(annaRow.approved().hours().summer()).isEqualByComparingTo("20.00");
		assertThat(annaRow.approved().weightedHours().year()).isEqualByComparingTo("35.00");
		assertThat(annaRow.approved().difference()).isEqualByComparingTo("5.00");
		assertThat(annaRow.approved().status()).isEqualTo(WorkloadStatus.OVER);

		TeacherWorkloadListItem bartoszRow = page.content().get(1);
		assertThat(bartoszRow.approved().hours().year()).isEqualByComparingTo("0.00");
		assertThat(bartoszRow.approved().status()).isEqualTo(WorkloadStatus.UNDER);
		assertThat(bartoszRow.planned().hours().year()).isEqualByComparingTo("40.00");
		assertThat(bartoszRow.planned().status()).isEqualTo(WorkloadStatus.MET);

		TeacherWorkloadListItem celinaRow = page.content().get(2);
		assertThat(celinaRow.planned().hours().year()).isEqualByComparingTo("0.00");
		assertThat(celinaRow.planned().status()).isEqualTo(WorkloadStatus.UNDER);

		TeacherWorkloadListItem dawidRow = page.content().get(3);
		assertThat(dawidRow.active()).isFalse();
		assertThat(dawidRow.effectivePensumHours()).isNull();
		assertThat(dawidRow.planned().status()).isEqualTo(WorkloadStatus.NO_PENSUM);
		assertThat(dawidRow.planned().difference()).isNull();
	}

	@Test
	@DisplayName("Filter status=OVER returns only teachers above the pensum; the variant decides which status is used")
	void statusFilter() {
		assertThat(list(WorkloadStatus.OVER, null, 0, 20).content())
				.extracting(TeacherWorkloadListItem::firstName).containsExactly("Anna");
		// Planned (default): Bartosz's DRAFT makes him MET; approved: he is UNDER together with Celina.
		assertThat(list(WorkloadStatus.MET, null, 0, 20).content())
				.extracting(TeacherWorkloadListItem::firstName).containsExactly("Bartosz");
		assertThat(list(WorkloadStatus.UNDER, WorkloadVariant.APPROVED, 0, 20).content())
				.extracting(TeacherWorkloadListItem::firstName).containsExactly("Bartosz", "Celina");
		assertThat(list(WorkloadStatus.NO_PENSUM, null, 0, 20).content())
				.extracting(TeacherWorkloadListItem::firstName).containsExactly("Dawid");
	}

	@Test
	@DisplayName("Paging keeps the order and the total; a page past the end is empty but still has the total")
	void paging() {
		PageResponse<TeacherWorkloadListItem> second = list(null, null, 1, 2);
		PageResponse<TeacherWorkloadListItem> pastTheEnd = list(null, null, 5, 2);

		assertThat(second.content()).extracting(TeacherWorkloadListItem::firstName).containsExactly("Celina", "Dawid");
		assertThat(second.totalElements()).isEqualTo(4);
		assertThat(second.totalPages()).isEqualTo(2);
		assertThat(pastTheEnd.content()).isEmpty();
		assertThat(pastTheEnd.totalElements()).isEqualTo(4);
	}

	@Test
	@DisplayName("Changing the class type weight to 1.5 turns 15 h of lecture into 22.5 weighted hours, in both views")
	void weightChange() {
		ClassType lecture = classTypeRepository.findById(lectureType.getId()).orElseThrow();
		lecture.setHourWeight(new BigDecimal("1.50"));
		flushAndClear(entityManager);

		TeacherWorkloadResponse detail = workloadService.getTeacherWorkload(anna.getId(), year.getId());
		TeacherWorkloadListItem row = list(null, null, 0, 20).content().getFirst();

		assertThat(detail.approved().hours().winter()).isEqualByComparingTo("15.00");
		assertThat(detail.approved().weightedHours().winter()).isEqualByComparingTo("22.50");
		assertThat(row.approved().weightedHours().winter()).isEqualByComparingTo("22.50");
		assertThat(row.approved().weightedHours().year()).isEqualByComparingTo("42.50");
	}

	@Test
	@DisplayName("The list query and the teacher view give the same sums and statuses")
	void listMatchesDetail() {
		List<TeacherWorkloadListItem> rows = list(null, null, 0, 20).content();

		for (TeacherWorkloadListItem row : rows) {
			TeacherWorkloadResponse detail = workloadService.getTeacherWorkload(row.teacherId(), year.getId());
			assertThat(detail.approved()).isEqualTo(row.approved());
			assertThat(detail.planned()).isEqualTo(row.planned());
			assertThat(detail.unitId()).isEqualTo(row.unitId());
		}
		TeacherWorkloadResponse annaDetail = workloadService.getTeacherWorkload(anna.getId(), year.getId());
		assertThat(annaDetail.assignments()).extracting(WorkloadAssignmentItem::term)
				.containsExactly(Term.WINTER, Term.SUMMER);
	}

	private PageResponse<TeacherWorkloadListItem> list(WorkloadStatus status, WorkloadVariant variant, int page, int size) {
		return workloadService.getYearWorkloads(year.getId(), unit.getId(), status, variant, page, size);
	}

	private Teacher teacher(AcademicDegree degree, Position position, String firstName, boolean active) {
		Teacher teacher = new Teacher(degree, firstName, "Obciazenie-Test", firstName.toLowerCase() + ".sf44@test.example");
		teacher.setActive(active);
		teacher = teacherRepository.save(teacher);
		employmentRepository.save(new Employment(teacher, unit, position, EmployeeGroup.RESEARCH_TEACHING,
				EmploymentType.PRIMARY, new BigDecimal("1.00"), LocalDate.of(2030, 10, 1), null));
		return teacher;
	}

	private void assign(ClassGroup group, Teacher teacher, String share, AssignmentStatus status) {
		TeachingAssignment assignment = new TeachingAssignment(group, teacher, new BigDecimal(share));
		assignment.setStatus(status);
		assignmentRepository.save(assignment);
	}

	private void pensum(Teacher teacher, String effective) {
		pensumRepository.save(new TeacherPensum(teacher, year, new BigDecimal(effective), BigDecimal.ZERO,
				Instant.parse("2038-10-15T10:00:00Z")));
	}
}
