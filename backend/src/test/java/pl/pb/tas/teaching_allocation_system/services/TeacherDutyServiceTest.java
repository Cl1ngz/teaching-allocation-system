package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.CreateTeacherDutyRequest;
import pl.pb.tas.teaching_allocation_system.models.TeacherDutyResponse;
import pl.pb.tas.teaching_allocation_system.models.UpdateTeacherDutyRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicDegree;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicYear;
import pl.pb.tas.teaching_allocation_system.models.entities.DutyType;
import pl.pb.tas.teaching_allocation_system.models.entities.Teacher;
import pl.pb.tas.teaching_allocation_system.models.entities.TeacherDuty;
import pl.pb.tas.teaching_allocation_system.models.enums.DutyCategory;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicYearRepository;
import pl.pb.tas.teaching_allocation_system.repositories.DutyTypeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherDutyRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeacherDutyServiceTest {

	private final TeacherDutyRepository dutyRepository = mock(TeacherDutyRepository.class);
	private final TeacherRepository teacherRepository = mock(TeacherRepository.class);
	private final AcademicYearRepository yearRepository = mock(AcademicYearRepository.class);
	private final DutyTypeRepository dutyTypeRepository = mock(DutyTypeRepository.class);
	private final PensumService pensumService = mock(PensumService.class);

	private final TeacherDutyService service = new TeacherDutyService(
			dutyRepository, teacherRepository, yearRepository, dutyTypeRepository, pensumService);

	@Test
	void createsDutyUsingDefaultReductionHoursAndRecalculatesPensum() {
		Teacher teacher = teacher(7L);
		AcademicYear year = year(1L, "2026/2027");
		DutyType dean = dutyType(2L, "DEAN", new BigDecimal("120.00"));

		when(teacherRepository.findById(7L)).thenReturn(Optional.of(teacher));
		when(yearRepository.findById(1L)).thenReturn(Optional.of(year));
		when(dutyTypeRepository.findById(2L)).thenReturn(Optional.of(dean));
		when(dutyRepository.saveAndFlush(any(TeacherDuty.class))).thenAnswer(inv -> {
			TeacherDuty d = inv.getArgument(0);
			ReflectionTestUtils.setField(d, "id", 15L);
			return d;
		});

		TeacherDutyResponse created = service.createDuty(7L, new CreateTeacherDutyRequest(
				1L, 2L, null, "  Wydział Informatyki "));

		assertThat(created.id()).isEqualTo(15L);
		assertThat(created.reductionHours()).isEqualByComparingTo("120.00");
		assertThat(created.note()).isEqualTo("Wydział Informatyki");
		verify(pensumService).recalculateIfPossible(7L, 1L);
	}

	@Test
	void rejectsMissingReductionWhenDutyTypeHasNoDefault() {
		Teacher teacher = teacher(7L);
		AcademicYear year = year(1L, "2026/2027");
		DutyType other = dutyType(6L, "OTHER_DUTY", null);

		when(teacherRepository.findById(7L)).thenReturn(Optional.of(teacher));
		when(yearRepository.findById(1L)).thenReturn(Optional.of(year));
		when(dutyTypeRepository.findById(6L)).thenReturn(Optional.of(other));

		assertThatThrownBy(() -> service.createDuty(7L, new CreateTeacherDutyRequest(1L, 6L, null, null)))
				.isInstanceOf(ApplicationException.class)
				.satisfies(ex -> {
					ApplicationException appEx = (ApplicationException) ex;
					assertThat(appEx.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
					assertThat(appEx.getFieldErrors()).extracting("field").containsExactly("reductionHours");
				});
	}

	@Test
	void updatesDutyAcrossYearsAndRecalculatesBothYears() {
		Teacher teacher = teacher(7L);
		AcademicYear oldYear = year(1L, "2026/2027");
		AcademicYear newYear = year(2L, "2027/2028");
		DutyType dutyType = dutyType(3L, "HEAD_OF_DEPARTMENT", new BigDecimal("45.00"));
		TeacherDuty existing = new TeacherDuty(teacher, oldYear, dutyType, new BigDecimal("45.00"));
		ReflectionTestUtils.setField(existing, "id", 10L);

		when(dutyRepository.findWithDetailsById(10L)).thenReturn(Optional.of(existing));
		when(yearRepository.findById(2L)).thenReturn(Optional.of(newYear));
		when(dutyTypeRepository.findById(3L)).thenReturn(Optional.of(dutyType));
		when(dutyRepository.saveAndFlush(any(TeacherDuty.class))).thenAnswer(inv -> inv.getArgument(0));

		TeacherDutyResponse updated = service.updateDuty(10L, new UpdateTeacherDutyRequest(
				2L, 3L, new BigDecimal("60.00"), null));

		assertThat(updated.academicYearId()).isEqualTo(2L);
		assertThat(updated.reductionHours()).isEqualByComparingTo("60.00");
		verify(pensumService).recalculateIfPossible(7L, 2L);
		verify(pensumService).recalculateIfPossible(7L, 1L);
	}

	@Test
	void deletesDutyAndRecalculatesPensum() {
		Teacher teacher = teacher(7L);
		AcademicYear year = year(1L, "2026/2027");
		DutyType dutyType = dutyType(2L, "DEAN", new BigDecimal("120.00"));
		TeacherDuty existing = new TeacherDuty(teacher, year, dutyType, new BigDecimal("120.00"));
		ReflectionTestUtils.setField(existing, "id", 10L);

		when(dutyRepository.findWithDetailsById(10L)).thenReturn(Optional.of(existing));

		service.deleteDuty(10L);

		verify(dutyRepository).delete(existing);
		verify(dutyRepository).flush();
		verify(pensumService).recalculateIfPossible(7L, 1L);
	}

	@Test
	void listsTeacherDutiesFilteredByYear() {
		Teacher teacher = teacher(7L);
		AcademicYear year = year(1L, "2026/2027");
		DutyType dutyType = dutyType(2L, "DEAN", new BigDecimal("120.00"));
		TeacherDuty existing = new TeacherDuty(teacher, year, dutyType, new BigDecimal("120.00"));
		ReflectionTestUtils.setField(existing, "id", 10L);

		when(teacherRepository.findById(7L)).thenReturn(Optional.of(teacher));
		when(yearRepository.existsById(1L)).thenReturn(true);
		when(dutyRepository.findWithDetailsByTeacherIdAndAcademicYearIdOrderByIdAsc(7L, 1L))
				.thenReturn(List.of(existing));

		List<TeacherDutyResponse> result = service.getTeacherDuties(7L, 1L);
		assertThat(result).hasSize(1);
		assertThat(result.getFirst().dutyTypeCode()).isEqualTo("DEAN");
	}

	private static Teacher teacher(Long id) {
		Teacher t = new Teacher(new AcademicDegree("DR", "doktor", 20), "Jan", "Kowalski", "jan@pb.edu.pl");
		ReflectionTestUtils.setField(t, "id", id);
		return t;
	}

	private static AcademicYear year(Long id, String label) {
		AcademicYear y = new AcademicYear(label, LocalDate.of(2026, 10, 1), LocalDate.of(2027, 9, 30));
		ReflectionTestUtils.setField(y, "id", id);
		return y;
	}

	private static DutyType dutyType(Long id, String code, BigDecimal defaultReduction) {
		DutyType d = new DutyType(code, code.toLowerCase(), DutyCategory.ADMINISTRATIVE, defaultReduction);
		ReflectionTestUtils.setField(d, "id", id);
		return d;
	}
}
