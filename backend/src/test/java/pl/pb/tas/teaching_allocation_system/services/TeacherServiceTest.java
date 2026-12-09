package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.CreateTeacherRequest;
import pl.pb.tas.teaching_allocation_system.models.PageResponse;
import pl.pb.tas.teaching_allocation_system.models.TeacherDetail;
import pl.pb.tas.teaching_allocation_system.models.TeacherListItem;
import pl.pb.tas.teaching_allocation_system.models.TeacherSummary;
import pl.pb.tas.teaching_allocation_system.models.UpdateTeacherRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicDegree;
import pl.pb.tas.teaching_allocation_system.models.entities.Employment;
import pl.pb.tas.teaching_allocation_system.models.entities.OrganizationalUnit;
import pl.pb.tas.teaching_allocation_system.models.entities.Position;
import pl.pb.tas.teaching_allocation_system.models.entities.Teacher;
import pl.pb.tas.teaching_allocation_system.models.enums.EmployeeGroup;
import pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType;
import pl.pb.tas.teaching_allocation_system.models.enums.UnitType;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicDegreeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.EmploymentRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherSpecializationRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TeacherServiceTest {

	private static final Clock FIXED_CLOCK =
			Clock.fixed(Instant.parse("2026-11-20T10:00:00Z"), ZoneOffset.UTC);

	private final TeacherRepository repository = mock(TeacherRepository.class);
	private final AcademicDegreeRepository degreeRepository = mock(AcademicDegreeRepository.class);
	private final EmploymentRepository employmentRepository = mock(EmploymentRepository.class);
	private final TeacherSpecializationRepository specializationRepository = mock(TeacherSpecializationRepository.class);
	private final TeacherService service = new TeacherService(
			repository, degreeRepository, employmentRepository, specializationRepository, FIXED_CLOCK);

	@Test
	void mapsSummaryAndPaginates() {
		TeacherSummary summary = new TeacherSummary(
				1L, "Jan", "Kowalski", "jan@example.com", true,
				"PROF", "profesor", 10L, "Wydzial", "profesor");
		when(repository.findSummaries(any(), isNull(), isNull(), isNull(), any(Pageable.class)))
				.thenReturn(new PageImpl<>(List.of(summary)));

		PageResponse<TeacherListItem> result = service.getTeachers(0, 20, null);

		assertThat(result.content()).hasSize(1);
		assertThat(result.content().getFirst().unitName()).isEqualTo("Wydzial");
		assertThat(result.totalElements()).isEqualTo(1);
	}

	@Test
	void rejectsInvalidPageSizeAndSort() {
		assertThatThrownBy(() -> service.getTeachers(-1, 20, null))
				.isInstanceOf(ApplicationException.class);
		assertThatThrownBy(() -> service.getTeachers(0, 101, null))
				.isInstanceOf(ApplicationException.class);
		assertThatThrownBy(() -> service.getTeachers(0, 20, new String[]{"unknown,asc"}))
				.isInstanceOf(ApplicationException.class);
	}

	@Test
	void returnsTheRequestedPageAndTotals() {
		TeacherSummary first = new TeacherSummary(
				1L, "Adam", "Abacki", "adam@example.com", true,
				"DR", "doktor", null, null, null);
		PageImpl<TeacherSummary> page = new PageImpl<>(
				List.of(first), PageRequest.of(1, 1), 3);
		when(repository.findSummaries(any(), isNull(), isNull(), isNull(), any(Pageable.class)))
				.thenReturn(page);

		PageResponse<TeacherListItem> result = service.getTeachers(1, 1, null);

		assertThat(result.page()).isEqualTo(1);
		assertThat(result.size()).isEqualTo(1);
		assertThat(result.totalElements()).isEqualTo(3);
		assertThat(result.totalPages()).isEqualTo(3);
		assertThat(result.content()).hasSize(1);
	}

	@Test
	void passesFiltersToRepository() {
		when(repository.findSummaries(any(), eq(true), eq(5L), eq("%kowal%"), any(Pageable.class)))
				.thenReturn(new PageImpl<>(List.of()));

		service.getTeachers(true, 5L, "  KoWaL ", 0, 20, null);

		verify(repository).findSummaries(
				eq(LocalDate.of(2026, 11, 20)), eq(true), eq(5L), eq("%kowal%"), any(Pageable.class));
	}

	@Test
	void parsesSpringMvcSplitSortTokens() {
		when(repository.findSummaries(any(), isNull(), isNull(), isNull(), any(Pageable.class)))
				.thenReturn(new PageImpl<>(List.of()));

		service.getTeachers(null, null, null, 0, 20, new String[]{"lastName", "desc", "firstName", "asc"});

		ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
		verify(repository).findSummaries(any(), isNull(), isNull(), isNull(), pageableCaptor.capture());
		assertThat(pageableCaptor.getValue().getSort()).isEqualTo(
				Sort.by(Sort.Order.desc("lastName"), Sort.Order.asc("firstName")));
	}

	@Test
	void createsTeacherWithLowercaseEmailAndNoEmployments() {
		AcademicDegree degree = degree(2L, "DR", "doktor", 20);
		when(degreeRepository.findById(2L)).thenReturn(Optional.of(degree));
		when(repository.findByEmailIgnoreCase("jan.kowalski@pb.edu.pl")).thenReturn(Optional.empty());
		when(repository.findByUsosId("USOS-1")).thenReturn(Optional.empty());
		when(repository.save(any(Teacher.class))).thenAnswer(inv -> {
			Teacher t = inv.getArgument(0);
			ReflectionTestUtils.setField(t, "id", 42L);
			return t;
		});

		TeacherDetail created = service.createTeacher(
				new CreateTeacherRequest("  Jan ", " Kowalski ", " Jan.Kowalski@PB.edu.pl ", 2L, " USOS-1 "));

		assertThat(created.id()).isEqualTo(42L);
		assertThat(created.firstName()).isEqualTo("Jan");
		assertThat(created.lastName()).isEqualTo("Kowalski");
		assertThat(created.email()).isEqualTo("jan.kowalski@pb.edu.pl");
		assertThat(created.usosId()).isEqualTo("USOS-1");
		assertThat(created.active()).isTrue();
		assertThat(created.academicDegreeId()).isEqualTo(2L);
		assertThat(created.currentUnitId()).isNull();
		assertThat(created.currentUnitName()).isNull();
		assertThat(created.employments()).isEmpty();
	}

	@Test
	void rejectsMissingAcademicDegreeWithFieldError() {
		when(degreeRepository.findById(99L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.createTeacher(
				new CreateTeacherRequest("Jan", "Kowalski", "jan@pb.edu.pl", 99L, null)))
				.isInstanceOf(ApplicationException.class)
				.satisfies(ex -> {
					ApplicationException appEx = (ApplicationException) ex;
					assertThat(appEx.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
					assertThat(appEx.getFieldErrors()).hasSize(1);
					assertThat(appEx.getFieldErrors().getFirst().field()).isEqualTo("academicDegreeId");
				});
	}

	@Test
	void rejectsDuplicateEmailCaseInsensitively() {
		AcademicDegree degree = degree(2L, "DR", "doktor", 20);
		Teacher existing = new Teacher(degree, "Anna", "Nowak", "jan@pb.edu.pl");
		ReflectionTestUtils.setField(existing, "id", 10L);

		when(degreeRepository.findById(2L)).thenReturn(Optional.of(degree));
		when(repository.findByEmailIgnoreCase("jan@pb.edu.pl")).thenReturn(Optional.of(existing));

		assertThatThrownBy(() -> service.createTeacher(
				new CreateTeacherRequest("Jan", "Kowalski", "JAN@PB.EDU.PL", 2L, null)))
				.isInstanceOf(ApplicationException.class)
				.extracting("errorCode")
				.isEqualTo(ErrorCode.CONFLICT);
	}

	@Test
	void getTeacherIncludesCurrentPrimaryAndEmploymentHistory() {
		AcademicDegree degree = degree(2L, "DR", "doktor", 20);
		Teacher teacher = new Teacher(degree, "Jan", "Kowalski", "jan@pb.edu.pl");
		ReflectionTestUtils.setField(teacher, "id", 7L);

		OrganizationalUnit unit = new OrganizationalUnit(UnitType.DEPARTMENT, "Katedra", null);
		ReflectionTestUtils.setField(unit, "id", 3L);
		Position position = new Position("ADIUNKT", "adiunkt");
		ReflectionTestUtils.setField(position, "id", 4L);

		Employment currentPrimary = new Employment(
				teacher, unit, position, EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY,
				new BigDecimal("1.00"), LocalDate.of(2020, 10, 1), null);
		ReflectionTestUtils.setField(currentPrimary, "id", 100L);

		Employment endedPrimary = new Employment(
				teacher, unit, position, EmployeeGroup.TEACHING, EmploymentType.PRIMARY,
				new BigDecimal("1.00"), LocalDate.of(2015, 10, 1), LocalDate.of(2020, 9, 30));
		ReflectionTestUtils.setField(endedPrimary, "id", 99L);

		when(repository.findWithDegreeById(7L)).thenReturn(Optional.of(teacher));
		when(employmentRepository.findByTeacherIdOrderByValidFromDesc(7L))
				.thenReturn(List.of(currentPrimary, endedPrimary));

		TeacherDetail detail = service.getTeacher(7L);

		assertThat(detail.currentUnitId()).isEqualTo(3L);
		assertThat(detail.currentUnitName()).isEqualTo("Katedra");
		assertThat(detail.currentPositionName()).isEqualTo("adiunkt");
		assertThat(detail.employments()).hasSize(2);
		assertThat(detail.employments().get(0).current()).isTrue();
		assertThat(detail.employments().get(1).current()).isFalse();
	}

	@Test
	void updatesAndTogglesActive() {
		AcademicDegree dr = degree(2L, "DR", "doktor", 20);
		AcademicDegree drHab = degree(3L, "DR_HAB", "doktor habilitowany", 30);
		Teacher teacher = new Teacher(dr, "Jan", "Kowalski", "jan@pb.edu.pl");
		ReflectionTestUtils.setField(teacher, "id", 7L);

		when(repository.findWithDegreeById(7L)).thenReturn(Optional.of(teacher));
		when(degreeRepository.findById(3L)).thenReturn(Optional.of(drHab));
		when(repository.findByEmailIgnoreCase("jan.nowak@pb.edu.pl")).thenReturn(Optional.empty());
		when(repository.saveAndFlush(any(Teacher.class))).thenAnswer(inv -> inv.getArgument(0));
		when(employmentRepository.findByTeacherIdOrderByValidFromDesc(7L)).thenReturn(List.of());

		TeacherDetail updated = service.updateTeacher(
				7L, new UpdateTeacherRequest("Jan", "Nowak", "JAN.NOWAK@pb.edu.pl", 3L, null));
		assertThat(updated.lastName()).isEqualTo("Nowak");
		assertThat(updated.email()).isEqualTo("jan.nowak@pb.edu.pl");
		assertThat(updated.degreeCode()).isEqualTo("DR_HAB");

		TeacherDetail deactivated = service.setActive(7L, false);
		assertThat(deactivated.active()).isFalse();

		assertThatThrownBy(() -> service.setActive(7L, false))
				.isInstanceOf(ApplicationException.class)
				.extracting("errorCode")
				.isEqualTo(ErrorCode.CONFLICT);

		TeacherDetail activated = service.setActive(7L, true);
		assertThat(activated.active()).isTrue();
	}

	private static AcademicDegree degree(Long id, String code, String name, int rank) {
		AcademicDegree d = new AcademicDegree(code, name, rank);
		ReflectionTestUtils.setField(d, "id", id);
		return d;
	}
}
