package pl.pb.tas.teaching_allocation_system.services;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.TeacherWorkloadResponse;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicDegree;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicYear;
import pl.pb.tas.teaching_allocation_system.models.entities.OrganizationalUnit;
import pl.pb.tas.teaching_allocation_system.models.entities.Teacher;
import pl.pb.tas.teaching_allocation_system.models.enums.AssignmentStatus;
import pl.pb.tas.teaching_allocation_system.models.enums.UnitType;
import pl.pb.tas.teaching_allocation_system.models.enums.WorkloadStatus;
import pl.pb.tas.teaching_allocation_system.models.enums.WorkloadVariant;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicYearRepository;
import pl.pb.tas.teaching_allocation_system.repositories.EmploymentRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherPensumRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeachingAssignmentRepository;
import pl.pb.tas.teaching_allocation_system.repositories.WorkloadRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static pl.pb.tas.teaching_allocation_system.TestHelper.withId;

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
}
