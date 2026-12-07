package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.CreateEmploymentRequest;
import pl.pb.tas.teaching_allocation_system.models.EndEmploymentRequest;
import pl.pb.tas.teaching_allocation_system.models.TeacherEmploymentItem;
import pl.pb.tas.teaching_allocation_system.models.UpdateEmploymentRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicDegree;
import pl.pb.tas.teaching_allocation_system.models.entities.Employment;
import pl.pb.tas.teaching_allocation_system.models.entities.OrganizationalUnit;
import pl.pb.tas.teaching_allocation_system.models.entities.Position;
import pl.pb.tas.teaching_allocation_system.models.entities.Teacher;
import pl.pb.tas.teaching_allocation_system.models.enums.EmployeeGroup;
import pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType;
import pl.pb.tas.teaching_allocation_system.models.enums.UnitType;
import pl.pb.tas.teaching_allocation_system.repositories.EmploymentRepository;
import pl.pb.tas.teaching_allocation_system.repositories.OrganizationalUnitRepository;
import pl.pb.tas.teaching_allocation_system.repositories.PositionRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class EmploymentServiceTest {

	private static final Clock FIXED_CLOCK =
			Clock.fixed(Instant.parse("2026-11-20T10:00:00Z"), ZoneOffset.UTC);

	private final EmploymentRepository employmentRepository = mock(EmploymentRepository.class);
	private final TeacherRepository teacherRepository = mock(TeacherRepository.class);
	private final OrganizationalUnitRepository unitRepository = mock(OrganizationalUnitRepository.class);
	private final PositionRepository positionRepository = mock(PositionRepository.class);
	private final EmploymentService service = new EmploymentService(
			employmentRepository, teacherRepository, unitRepository, positionRepository, FIXED_CLOCK);

	@Test
	void createsPrimaryEmploymentAfterPreviousEnds() {
		Teacher teacher = teacher(7L);
		OrganizationalUnit unit = unit(3L, true);
		Position position = position(4L);
		Employment ended = new Employment(
				teacher, unit, position, EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY,
				new BigDecimal("1.00"), LocalDate.of(2020, 10, 1), LocalDate.of(2026, 9, 30));
		ReflectionTestUtils.setField(ended, "id", 10L);

		when(teacherRepository.findById(7L)).thenReturn(Optional.of(teacher));
		when(unitRepository.findById(3L)).thenReturn(Optional.of(unit));
		when(positionRepository.findById(4L)).thenReturn(Optional.of(position));
		when(employmentRepository.findByTeacherIdAndEmploymentType(7L, EmploymentType.PRIMARY))
				.thenReturn(List.of(ended));
		when(employmentRepository.save(any(Employment.class))).thenAnswer(inv -> {
			Employment e = inv.getArgument(0);
			ReflectionTestUtils.setField(e, "id", 11L);
			return e;
		});

		TeacherEmploymentItem created = service.createEmployment(7L, new CreateEmploymentRequest(
				3L, 4L, EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY,
				new BigDecimal("1.00"), LocalDate.of(2026, 10, 1), null));

		assertThat(created.id()).isEqualTo(11L);
		assertThat(created.current()).isTrue();
	}

	@Test
	void rejectsOverlappingPrimaryEmploymentWithConflict() {
		Teacher teacher = teacher(7L);
		OrganizationalUnit unit = unit(3L, true);
		Position position = position(4L);
		Employment existing = new Employment(
				teacher, unit, position, EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY,
				new BigDecimal("1.00"), LocalDate.of(2020, 10, 1), LocalDate.of(2026, 10, 1));
		ReflectionTestUtils.setField(existing, "id", 10L);

		when(teacherRepository.findById(7L)).thenReturn(Optional.of(teacher));
		when(unitRepository.findById(3L)).thenReturn(Optional.of(unit));
		when(positionRepository.findById(4L)).thenReturn(Optional.of(position));
		when(employmentRepository.findByTeacherIdAndEmploymentType(7L, EmploymentType.PRIMARY))
				.thenReturn(List.of(existing));

		assertThatThrownBy(() -> service.createEmployment(7L, new CreateEmploymentRequest(
				3L, 4L, EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY,
				new BigDecimal("1.00"), LocalDate.of(2026, 10, 1), null)))
				.isInstanceOf(ApplicationException.class)
				.extracting("errorCode")
				.isEqualTo(ErrorCode.CONFLICT);
	}

	@Test
	void allowsSecondaryAtSameTimeAsPrimary() {
		Teacher teacher = teacher(7L);
		OrganizationalUnit unit = unit(3L, true);
		Position position = position(4L);

		when(teacherRepository.findById(7L)).thenReturn(Optional.of(teacher));
		when(unitRepository.findById(3L)).thenReturn(Optional.of(unit));
		when(positionRepository.findById(4L)).thenReturn(Optional.of(position));
		when(employmentRepository.save(any(Employment.class))).thenAnswer(inv -> {
			Employment e = inv.getArgument(0);
			ReflectionTestUtils.setField(e, "id", 12L);
			return e;
		});

		TeacherEmploymentItem secondary = service.createEmployment(7L, new CreateEmploymentRequest(
				3L, 4L, EmployeeGroup.TEACHING, EmploymentType.SECONDARY,
				new BigDecimal("0.50"), LocalDate.of(2026, 10, 1), null));

		assertThat(secondary.employmentType()).isEqualTo(EmploymentType.SECONDARY);
	}

	@Test
	void rejectsInactiveUnitAndInvalidPeriodAndMissingPosition() {
		Teacher teacher = teacher(7L);
		OrganizationalUnit inactiveUnit = unit(3L, false);
		OrganizationalUnit activeUnit = unit(4L, true);

		when(teacherRepository.findById(7L)).thenReturn(Optional.of(teacher));
		when(unitRepository.findById(3L)).thenReturn(Optional.of(inactiveUnit));
		when(unitRepository.findById(4L)).thenReturn(Optional.of(activeUnit));
		when(positionRepository.findById(99L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.createEmployment(7L, new CreateEmploymentRequest(
				4L, 99L, EmployeeGroup.TEACHING, EmploymentType.PRIMARY,
				new BigDecimal("1.00"), LocalDate.of(2026, 10, 10), LocalDate.of(2026, 10, 1))))
				.isInstanceOf(ApplicationException.class)
				.satisfies(ex -> assertThat(((ApplicationException) ex).getFieldErrors())
						.extracting("field").containsExactly("validTo"));

		assertThatThrownBy(() -> service.createEmployment(7L, new CreateEmploymentRequest(
				3L, 99L, EmployeeGroup.TEACHING, EmploymentType.PRIMARY,
				new BigDecimal("1.00"), LocalDate.of(2026, 10, 1), null)))
				.isInstanceOf(ApplicationException.class)
				.satisfies(ex -> assertThat(((ApplicationException) ex).getFieldErrors())
						.extracting("field").containsExactly("unitId"));

		assertThatThrownBy(() -> service.createEmployment(7L, new CreateEmploymentRequest(
				4L, 99L, EmployeeGroup.TEACHING, EmploymentType.PRIMARY,
				new BigDecimal("1.00"), LocalDate.of(2026, 10, 1), null)))
				.isInstanceOf(ApplicationException.class)
				.satisfies(ex -> assertThat(((ApplicationException) ex).getFieldErrors())
						.extracting("field").containsExactly("positionId"));
	}

	@Test
	void updatesAndEndsEmployment() {
		Teacher teacher = teacher(7L);
		OrganizationalUnit unit = unit(3L, true);
		Position position = position(4L);
		Employment employment = new Employment(
				teacher, unit, position, EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY,
				new BigDecimal("1.00"), LocalDate.of(2026, 10, 1), null);
		ReflectionTestUtils.setField(employment, "id", 20L);

		when(employmentRepository.findWithDetailsById(20L)).thenReturn(Optional.of(employment));
		when(unitRepository.findById(3L)).thenReturn(Optional.of(unit));
		when(positionRepository.findById(4L)).thenReturn(Optional.of(position));
		when(employmentRepository.findByTeacherIdAndEmploymentType(7L, EmploymentType.PRIMARY))
				.thenReturn(List.of(employment));
		when(employmentRepository.saveAndFlush(any(Employment.class))).thenAnswer(inv -> inv.getArgument(0));

		TeacherEmploymentItem updated = service.updateEmployment(20L, new UpdateEmploymentRequest(
				3L, 4L, EmployeeGroup.TEACHING, EmploymentType.PRIMARY,
				new BigDecimal("0.75"), LocalDate.of(2026, 10, 1), null));
		assertThat(updated.fte()).isEqualByComparingTo("0.75");
		assertThat(updated.employeeGroup()).isEqualTo(EmployeeGroup.TEACHING);

		assertThatThrownBy(() -> service.endEmployment(20L, new EndEmploymentRequest(LocalDate.of(2026, 9, 30))))
				.isInstanceOf(ApplicationException.class)
				.satisfies(ex -> assertThat(((ApplicationException) ex).getFieldErrors())
						.extracting("field").containsExactly("validTo"));

		TeacherEmploymentItem ended = service.endEmployment(20L, new EndEmploymentRequest(LocalDate.of(2026, 11, 19)));
		assertThat(ended.validTo()).isEqualTo(LocalDate.of(2026, 11, 19));
		assertThat(ended.current()).isFalse();
	}
	
	@Test
	void getEmploymentAndUpdateInDeactivatedUnitWhenUnitUnchanged() {
		Teacher teacher = teacher(7L);
		OrganizationalUnit deactivatedUnit = unit(3L, false);
		Position position = position(4L);
		Employment employment = new Employment(
				teacher, deactivatedUnit, position, EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY,
				new BigDecimal("1.00"), LocalDate.of(2026, 10, 1), null);
		ReflectionTestUtils.setField(employment, "id", 20L);
		when(employmentRepository.findWithDetailsById(20L)).thenReturn(Optional.of(employment));
		when(positionRepository.findById(4L)).thenReturn(Optional.of(position));
		when(employmentRepository.findByTeacherIdAndEmploymentType(7L, EmploymentType.PRIMARY))
				.thenReturn(List.of(employment));
		when(employmentRepository.saveAndFlush(any(Employment.class))).thenAnswer(inv -> inv.getArgument(0));
		TeacherEmploymentItem fetched = service.getEmployment(20L);
		assertThat(fetched.id()).isEqualTo(20L);
		TeacherEmploymentItem updated = service.updateEmployment(20L, new UpdateEmploymentRequest(
				3L, 4L, EmployeeGroup.TEACHING, EmploymentType.PRIMARY,
				new BigDecimal("0.50"), LocalDate.of(2026, 10, 1), null));
		assertThat(updated.fte()).isEqualByComparingTo("0.50");
	}

	private static Teacher teacher(Long id) {
		AcademicDegree degree = new AcademicDegree("DR", "doktor", 20);
		Teacher t = new Teacher(degree, "Jan", "Kowalski", "jan@pb.edu.pl");
		ReflectionTestUtils.setField(t, "id", id);
		return t;
	}

	private static OrganizationalUnit unit(Long id, boolean active) {
		OrganizationalUnit u = new OrganizationalUnit(UnitType.DEPARTMENT, "Katedra", null);
		u.setActive(active);
		ReflectionTestUtils.setField(u, "id", id);
		return u;
	}

	private static Position position(Long id) {
		Position p = new Position("ADIUNKT", "adiunkt");
		ReflectionTestUtils.setField(p, "id", id);
		return p;
	}
}
