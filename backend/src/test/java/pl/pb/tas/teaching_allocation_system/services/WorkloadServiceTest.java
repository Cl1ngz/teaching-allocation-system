package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.PageResponse;
import pl.pb.tas.teaching_allocation_system.models.TeacherWorkloadListItem;
import pl.pb.tas.teaching_allocation_system.models.TeacherWorkloadResponse;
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
import pl.pb.tas.teaching_allocation_system.repositories.AcademicYearRepository;
import pl.pb.tas.teaching_allocation_system.repositories.EmploymentRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherPensumRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeachingAssignmentRepository;
import pl.pb.tas.teaching_allocation_system.repositories.WorkloadRepository;
import pl.pb.tas.teaching_allocation_system.repositories.WorkloadRepository.VariantSums;
import pl.pb.tas.teaching_allocation_system.repositories.WorkloadRepository.WorkloadPage;
import pl.pb.tas.teaching_allocation_system.repositories.WorkloadRepository.WorkloadRow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WorkloadServiceTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 7);
	private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2026-12-07T12:00:00Z"), ZoneOffset.UTC);
	private static final long YEAR_ID = 1L;

	private final TeacherRepository teacherRepository = mock(TeacherRepository.class);
	private final AcademicYearRepository academicYearRepository = mock(AcademicYearRepository.class);
	private final TeachingAssignmentRepository assignmentRepository = mock(TeachingAssignmentRepository.class);
	private final TeacherPensumRepository pensumRepository = mock(TeacherPensumRepository.class);
	private final EmploymentRepository employmentRepository = mock(EmploymentRepository.class);
	private final WorkloadRepository workloadRepository = mock(WorkloadRepository.class);
	private final WorkloadService service = new WorkloadService(teacherRepository, academicYearRepository,
			assignmentRepository, pensumRepository, employmentRepository, workloadRepository, FIXED_CLOCK);

	private final AcademicYear year = withId(
			new AcademicYear("2026/2027", LocalDate.of(2026, 10, 1), LocalDate.of(2027, 9, 30)), YEAR_ID);
	private final OrganizationalUnit unit = withId(new OrganizationalUnit(UnitType.FACULTY, "Wydzial", null), 3L);
	private Teacher teacher;

	@BeforeEach
	void setUp() {
		when(academicYearRepository.findById(YEAR_ID)).thenReturn(Optional.of(year));
		teacher = withId(new Teacher(new AcademicDegree("DR", "doktor", 20), "Jan", "Kowalski", "jan@pb.edu.pl"), 7L);
		when(teacherRepository.findById(7L)).thenReturn(Optional.of(teacher));
	}

	@Test
	@DisplayName("Teacher workload: both variants, weighted hours against the pensum, unit from the current PRIMARY employment")
	void teacherWorkload() {
		Semester winter = new Semester(year, Term.WINTER, LocalDate.of(2026, 10, 1), LocalDate.of(2027, 2, 14));
		Course course = new Course(unit, "INF-BD", "Bazy danych", new BigDecimal("5.0"));
		ClassType lecture = new ClassType("LECTURE", "wykład", new BigDecimal("1.50"));
		ClassGroup group = withId(new ClassGroup(new CourseOffering(course, winter), lecture, "W1", new BigDecimal("30.00")), 11L);
		TeachingAssignment approved = withId(new TeachingAssignment(group, teacher, new BigDecimal("50.00")), 15L);
		approved.setStatus(AssignmentStatus.APPROVED);
		ClassGroup other = withId(new ClassGroup(new CourseOffering(course, winter), lecture, "W2", new BigDecimal("30.00")), 12L);
		TeachingAssignment draft = withId(new TeachingAssignment(other, teacher, new BigDecimal("50.00")), 16L);
		when(assignmentRepository.findByTeacherAndAcademicYear(7L, YEAR_ID, AssignmentStatus.CANCELLED))
				.thenReturn(List.of(approved, draft));

		TeacherPensum pensum = new TeacherPensum(teacher, year, new BigDecimal("30.00"), BigDecimal.ZERO,
				Instant.parse("2026-12-01T10:00:00Z"));
		ReflectionTestUtils.setField(pensum, "effectiveHours", new BigDecimal("30.00"));
		when(pensumRepository.findByTeacherIdAndAcademicYearId(7L, YEAR_ID)).thenReturn(Optional.of(pensum));

		Position adjunct = new Position("ADIUNKT", "adiunkt");
		Employment ended = withId(new Employment(teacher, withId(new OrganizationalUnit(UnitType.FACULTY, "Stary", null), 2L),
				adjunct, EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY, BigDecimal.ONE,
				LocalDate.of(2015, 10, 1), LocalDate.of(2020, 9, 30)), 1L);
		Employment current = withId(new Employment(teacher, unit, adjunct, EmployeeGroup.RESEARCH_TEACHING,
				EmploymentType.PRIMARY, BigDecimal.ONE, LocalDate.of(2020, 10, 1), null), 2L);
		when(employmentRepository.findByTeacherIdAndEmploymentType(7L, EmploymentType.PRIMARY))
				.thenReturn(List.of(ended, current));

		TeacherWorkloadResponse response = service.getTeacherWorkload(7L, YEAR_ID);

		assertThat(response.unitName()).isEqualTo("Wydzial");
		assertThat(response.effectivePensumHours()).isEqualByComparingTo("30.00");
		// Approved: 15 h x 1.5 = 22.5 weighted, below 30.
		assertThat(response.approved().hours().year()).isEqualByComparingTo("15.00");
		assertThat(response.approved().weightedHours().year()).isEqualByComparingTo("22.50");
		assertThat(response.approved().difference()).isEqualByComparingTo("-7.50");
		assertThat(response.approved().status()).isEqualTo(WorkloadStatus.UNDER);
		// Planned: 30 h x 1.5 = 45 weighted, above 30.
		assertThat(response.planned().weightedHours().year()).isEqualByComparingTo("45.00");
		assertThat(response.planned().status()).isEqualTo(WorkloadStatus.OVER);
		assertThat(response.assignments()).hasSize(2);
		assertThat(response.assignments().getFirst().weightedHours()).isEqualByComparingTo("22.50");
	}

	@Test
	@DisplayName("Teacher without a pensum snapshot gets NO_PENSUM and no difference")
	void teacherWithoutPensum() {
		when(assignmentRepository.findByTeacherAndAcademicYear(7L, YEAR_ID, AssignmentStatus.CANCELLED)).thenReturn(List.of());
		when(pensumRepository.findByTeacherIdAndAcademicYearId(7L, YEAR_ID)).thenReturn(Optional.empty());

		TeacherWorkloadResponse response = service.getTeacherWorkload(7L, YEAR_ID);

		assertThat(response.planned().status()).isEqualTo(WorkloadStatus.NO_PENSUM);
		assertThat(response.planned().difference()).isNull();
		assertThat(response.unitId()).isNull();
	}

	@Test
	@DisplayName("Unknown teacher or year gives 404")
	void notFound() {
		when(teacherRepository.findById(99L)).thenReturn(Optional.empty());
		when(academicYearRepository.findById(99L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.getTeacherWorkload(99L, YEAR_ID))
				.extracting("errorCode").isEqualTo(ErrorCode.NOT_FOUND);
		assertThatThrownBy(() -> service.getTeacherWorkload(7L, 99L))
				.extracting("errorCode").isEqualTo(ErrorCode.NOT_FOUND);
		assertThatThrownBy(() -> service.getYearWorkloads(99L, null, null, null, 0, null))
				.extracting("errorCode").isEqualTo(ErrorCode.NOT_FOUND);
	}

	@Test
	@DisplayName("List: PLANNED is the default variant, today's date comes from the Clock, pages are counted")
	void listDefaults() {
		VariantSums sums = new VariantSums(new BigDecimal("15.00"), BigDecimal.ZERO, new BigDecimal("15.00"),
				new BigDecimal("15.00"), BigDecimal.ZERO, new BigDecimal("15.00"), WorkloadStatus.UNDER);
		WorkloadRow row = new WorkloadRow(7L, "Jan", "Kowalski", true, 3L, "Wydzial", new BigDecimal("240.00"),
				null, sums, sums);
		when(workloadRepository.findWorkloads(YEAR_ID, TODAY, 3L, WorkloadStatus.UNDER, WorkloadVariant.PLANNED, 0, 20))
				.thenReturn(new WorkloadPage(List.of(row), 41));

		PageResponse<TeacherWorkloadListItem> page = service.getYearWorkloads(YEAR_ID, 3L, WorkloadStatus.UNDER, null, 0, null);

		assertThat(page.totalElements()).isEqualTo(41);
		assertThat(page.totalPages()).isEqualTo(3);
		assertThat(page.size()).isEqualTo(20);
		assertThat(page.content().getFirst().planned().difference()).isEqualByComparingTo("-225.00");
	}

	@Test
	@DisplayName("List: page below 0 or size outside 1..100 gives 400 VALIDATION_ERROR")
	void pagingValidation() {
		for (Integer size : new Integer[] { 0, 101 }) {
			assertThatThrownBy(() -> service.getYearWorkloads(YEAR_ID, null, null, WorkloadVariant.APPROVED, 0, size))
					.isInstanceOf(ApplicationException.class)
					.extracting("errorCode").isEqualTo(ErrorCode.VALIDATION_ERROR);
		}
		assertThatThrownBy(() -> service.getYearWorkloads(YEAR_ID, null, null, null, -1, 20))
				.extracting("errorCode").isEqualTo(ErrorCode.VALIDATION_ERROR);
		verify(workloadRepository, never()).findWorkloads(anyLong(), any(), any(), any(), any(), anyInt(), anyInt());
	}

	@Test
	@DisplayName("List: the chosen variant is passed to the query")
	void listVariant() {
		when(workloadRepository.findWorkloads(eq(YEAR_ID), eq(TODAY), isNull(), eq(WorkloadStatus.OVER),
				eq(WorkloadVariant.APPROVED), eq(0), eq(20))).thenReturn(new WorkloadPage(List.of(), 0));

		PageResponse<TeacherWorkloadListItem> page =
				service.getYearWorkloads(YEAR_ID, null, WorkloadStatus.OVER, WorkloadVariant.APPROVED, 0, 20);

		assertThat(page.content()).isEmpty();
		assertThat(page.totalPages()).isZero();
	}

	private static <T> T withId(T entity, Long id) {
		ReflectionTestUtils.setField(entity, "id", id);
		return entity;
	}
}
