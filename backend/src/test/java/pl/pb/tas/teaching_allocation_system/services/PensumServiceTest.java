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
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.PensumRecalculationResult;
import pl.pb.tas.teaching_allocation_system.models.PensumWarning;
import pl.pb.tas.teaching_allocation_system.models.TeacherPensumResponse;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicDegree;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicYear;
import pl.pb.tas.teaching_allocation_system.models.entities.Employment;
import pl.pb.tas.teaching_allocation_system.models.entities.OrganizationalUnit;
import pl.pb.tas.teaching_allocation_system.models.entities.PensumRule;
import pl.pb.tas.teaching_allocation_system.models.entities.Position;
import pl.pb.tas.teaching_allocation_system.models.entities.Teacher;
import pl.pb.tas.teaching_allocation_system.models.entities.TeacherPensum;
import pl.pb.tas.teaching_allocation_system.models.enums.EmployeeGroup;
import pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType;
import pl.pb.tas.teaching_allocation_system.models.enums.PensumWarningType;
import pl.pb.tas.teaching_allocation_system.models.enums.UnitType;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicYearRepository;
import pl.pb.tas.teaching_allocation_system.repositories.EmploymentRepository;
import pl.pb.tas.teaching_allocation_system.repositories.PensumRuleRepository;
import pl.pb.tas.teaching_allocation_system.repositories.PensumSnapshotRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherDutyRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherPensumRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PensumServiceTest {

	private static final Instant NOW = Instant.parse("2026-12-07T17:00:00Z");
	private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
	private static final long YEAR_ID = 3L;

	private final TeacherRepository teacherRepository = mock(TeacherRepository.class);
	private final AcademicYearRepository academicYearRepository = mock(AcademicYearRepository.class);
	private final EmploymentRepository employmentRepository = mock(EmploymentRepository.class);
	private final PensumRuleRepository pensumRuleRepository = mock(PensumRuleRepository.class);
	private final TeacherDutyRepository teacherDutyRepository = mock(TeacherDutyRepository.class);
	private final TeacherPensumRepository teacherPensumRepository = mock(TeacherPensumRepository.class);
	private final PensumSnapshotRepository pensumSnapshotRepository = mock(PensumSnapshotRepository.class);
	private final PensumService service = new PensumService(teacherRepository, academicYearRepository,
			employmentRepository, pensumRuleRepository, teacherDutyRepository, teacherPensumRepository,
			pensumSnapshotRepository, FIXED_CLOCK);

	private final AcademicYear year = withId(
			new AcademicYear("2026/2027", LocalDate.of(2026, 10, 1), LocalDate.of(2027, 9, 30)), YEAR_ID);
	private final Position adjunct = withId(new Position("ADIUNKT", "adiunkt"), 4L);
	private final OrganizationalUnit unit = new OrganizationalUnit(UnitType.DEPARTMENT, "Katedra", null);

	@BeforeEach
	void setUp() {
		when(academicYearRepository.findById(YEAR_ID)).thenReturn(Optional.of(year));
		when(teacherDutyRepository.findByTeacherIdAndAcademicYearId(anyLong(), eq(YEAR_ID))).thenReturn(List.of());
		when(teacherPensumRepository.saveAndFlush(any(TeacherPensum.class))).thenAnswer(inv -> inv.getArgument(0));
		// Only ADIUNKT RESEARCH_TEACHING PRIMARY has a rule; the TEACHING group has none.
		when(pensumRuleRepository.findInForceDuring(year.getStartDate(), year.getEndDate()))
				.thenReturn(List.of(rule("240.00")));
	}

	@Test
	@DisplayName("First calculation inserts a snapshot with calculatedAt from the Clock")
	void firstCalculationInsertsSnapshot() {
		Teacher teacher = teacher(7L);
		givenEmployments(teacher, employment(teacher, EmployeeGroup.RESEARCH_TEACHING));
		when(teacherPensumRepository.findByTeacherIdAndAcademicYearId(7L, YEAR_ID)).thenReturn(Optional.empty());

		TeacherPensumResponse response = service.recalculateTeacher(7L, YEAR_ID);

		ArgumentCaptor<TeacherPensum> saved = ArgumentCaptor.forClass(TeacherPensum.class);
		verify(teacherPensumRepository).saveAndFlush(saved.capture());
		assertThat(saved.getValue().getBaseHours()).isEqualByComparingTo("240.00");
		assertThat(saved.getValue().getReductionHours()).isEqualByComparingTo("0.00");
		assertThat(saved.getValue().getCalculatedAt()).isEqualTo(NOW);
		assertThat(response.baseHours()).isEqualByComparingTo("240.00");
		assertThat(response.calculatedAt()).isEqualTo(NOW);
		assertThat(response.stale()).isFalse();
		assertThat(response.employments()).hasSize(1);
	}

	@Test
	@DisplayName("Recalculation updates the existing snapshot and calculatedAt instead of adding a row")
	void recalculationOverwritesExistingSnapshot() {
		Teacher teacher = teacher(7L);
		givenEmployments(teacher, employment(teacher, EmployeeGroup.RESEARCH_TEACHING));
		TeacherPensum existing = new TeacherPensum(teacher, year, new BigDecimal("100.00"), BigDecimal.ZERO,
				Instant.parse("2026-11-01T08:00:00Z"));
		when(teacherPensumRepository.findByTeacherIdAndAcademicYearId(7L, YEAR_ID)).thenReturn(Optional.of(existing));

		service.recalculateTeacher(7L, YEAR_ID);

		verify(teacherPensumRepository).saveAndFlush(existing);
		assertThat(existing.getBaseHours()).isEqualByComparingTo("240.00");
		assertThat(existing.getCalculatedAt()).isEqualTo(NOW);
	}

	@Test
	@DisplayName("Whole year: a missing rule and a teacher without employment do not stop the run")
	void yearRecalculationCollectsWarnings() {
		Teacher ok = teacher(1L);
		Teacher noRule = teacher(2L);
		Teacher noEmployment = teacher(3L);
		when(teacherRepository.findByActiveTrueOrderByIdAsc()).thenReturn(List.of(ok, noRule, noEmployment));
		when(employmentRepository.findOverlappingForActiveTeachers(year.getStartDate(), year.getEndDate()))
				.thenReturn(List.of(employment(ok, EmployeeGroup.RESEARCH_TEACHING),
						employment(noRule, EmployeeGroup.TEACHING)));
		when(teacherDutyRepository.sumReductionsByTeacher(YEAR_ID))
				.thenReturn(List.of(reduction(1L, "30.00")));

		PensumRecalculationResult result = service.recalculateYear(YEAR_ID);

		assertThat(result.recalculatedCount()).isEqualTo(2);
		assertThat(result.academicYearLabel()).isEqualTo("2026/2027");
		assertThat(result.warnings()).extracting(PensumWarning::teacherId, PensumWarning::type)
				.containsExactly(
						tuple(2L, PensumWarningType.NO_PENSUM_RULE),
						tuple(3L, PensumWarningType.NO_EMPLOYMENT));
		// All snapshots in one write with the Clock time; nothing per teacher.
		verify(pensumSnapshotRepository).upsertAll(YEAR_ID, List.of(
				new PensumSnapshotRepository.Row(1L, new BigDecimal("240.00"), new BigDecimal("30.00")),
				new PensumSnapshotRepository.Row(2L, new BigDecimal("0.00"), new BigDecimal("0.00"))), NOW);
		verify(teacherPensumRepository, never()).saveAndFlush(any(TeacherPensum.class));
		verify(employmentRepository, never()).findOverlapping(anyLong(), any(), any());
	}

	@Test
	@DisplayName("One teacher without employment in the year: 409 and nothing saved")
	void teacherWithoutEmploymentIsConflict() {
		Teacher teacher = teacher(7L);
		givenEmployments(teacher);

		assertThatThrownBy(() -> service.recalculateTeacher(7L, YEAR_ID))
				.isInstanceOf(ApplicationException.class)
				.extracting("errorCode").isEqualTo(ErrorCode.CONFLICT);
		verify(teacherPensumRepository, never()).saveAndFlush(any(TeacherPensum.class));
	}

	@Test
	@DisplayName("GET for a year without a snapshot returns 404 NOT_FOUND")
	void missingSnapshotIsNotFound() {
		teacher(7L);
		when(teacherPensumRepository.findByTeacherIdAndAcademicYearId(7L, YEAR_ID)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.getPensum(7L, YEAR_ID))
				.isInstanceOf(ApplicationException.class)
				.hasMessageContaining("has not been calculated")
				.extracting("errorCode").isEqualTo(ErrorCode.NOT_FOUND);
	}

	@Test
	@DisplayName("GET marks the snapshot as stale when the current data gives other totals")
	void getMarksStaleSnapshot() {
		Teacher teacher = teacher(7L);
		givenEmployments(teacher, employment(teacher, EmployeeGroup.RESEARCH_TEACHING));
		TeacherPensum upToDate = new TeacherPensum(teacher, year, new BigDecimal("240.00"), new BigDecimal("0.00"), NOW);
		when(teacherPensumRepository.findByTeacherIdAndAcademicYearId(7L, YEAR_ID)).thenReturn(Optional.of(upToDate));

		assertThat(service.getPensum(7L, YEAR_ID).stale()).isFalse();

		upToDate.setBaseHours(new BigDecimal("200.00"));
		assertThat(service.getPensum(7L, YEAR_ID).stale()).isTrue();
	}

	@Test
	@DisplayName("Unknown teacher or academic year gives 404 NOT_FOUND")
	void unknownTeacherOrYearIsNotFound() {
		when(teacherRepository.findById(99L)).thenReturn(Optional.empty());
		when(academicYearRepository.findById(99L)).thenReturn(Optional.empty());
		teacher(7L);

		assertThatThrownBy(() -> service.recalculateTeacher(99L, YEAR_ID))
				.extracting("errorCode").isEqualTo(ErrorCode.NOT_FOUND);
		assertThatThrownBy(() -> service.recalculateYear(99L))
				.extracting("errorCode").isEqualTo(ErrorCode.NOT_FOUND);
		assertThatThrownBy(() -> service.getPensum(7L, 99L))
				.extracting("errorCode").isEqualTo(ErrorCode.NOT_FOUND);
	}

	private Teacher teacher(Long id) {
		Teacher teacher = withId(new Teacher(new AcademicDegree("DR", "doktor", 20), "Jan", "Kowalski",
				"t" + id + "@pb.edu.pl"), id);
		when(teacherRepository.findById(id)).thenReturn(Optional.of(teacher));
		return teacher;
	}

	private void givenEmployments(Teacher teacher, Employment... employments) {
		when(employmentRepository.findOverlapping(teacher.getId(), year.getStartDate(), year.getEndDate()))
				.thenReturn(List.of(employments));
	}

	private Employment employment(Teacher teacher, EmployeeGroup group) {
		return withId(new Employment(teacher, unit, adjunct, group, EmploymentType.PRIMARY,
				new BigDecimal("1.00"), LocalDate.of(2020, 10, 1), null), teacher.getId() * 10);
	}

	private PensumRule rule(String annualHours) {
		return new PensumRule(adjunct, EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY,
				new BigDecimal(annualHours), LocalDate.of(2024, 10, 1), null);
	}

	private static <T> T withId(T entity, Long id) {
		ReflectionTestUtils.setField(entity, "id", id);
		return entity;
	}

	private static TeacherDutyRepository.TeacherReduction reduction(Long teacherId, String hours) {
		return new TeacherDutyRepository.TeacherReduction() {

			@Override
			public Long getTeacherId() {
				return teacherId;
			}

			@Override
			public BigDecimal getReductionHours() {
				return new BigDecimal(hours);
			}
		};
	}
}
