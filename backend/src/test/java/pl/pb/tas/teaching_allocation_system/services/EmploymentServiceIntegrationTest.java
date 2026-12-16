package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.CreateEmploymentRequest;
import pl.pb.tas.teaching_allocation_system.models.CreateTeacherRequest;
import pl.pb.tas.teaching_allocation_system.models.EndEmploymentRequest;
import pl.pb.tas.teaching_allocation_system.models.PageResponse;
import pl.pb.tas.teaching_allocation_system.models.TeacherDetail;
import pl.pb.tas.teaching_allocation_system.models.TeacherEmploymentItem;
import pl.pb.tas.teaching_allocation_system.models.TeacherListItem;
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
import pl.pb.tas.teaching_allocation_system.repositories.OrganizationalUnitRepository;
import pl.pb.tas.teaching_allocation_system.repositories.PositionRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static pl.pb.tas.teaching_allocation_system.TestHelper.flushAndClear;

/**
 * Verifies employment creation, update, ending, PRIMARY overlap prevention
 * and teacher list reflection against real PostgreSQL. Requires Docker;
 * without it the class is skipped. Each test is rolled back.
 */
@SpringBootTest
@ActiveProfiles("dev")
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class EmploymentServiceIntegrationTest {

	@Container
	@ServiceConnection
	static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:15-alpine");

	@TestConfiguration
	static class FixedClockConfig {

		@Bean
		@Primary
		Clock fixedClock() {
			return Clock.fixed(Instant.parse("2026-11-20T10:00:00Z"), ZoneOffset.UTC);
		}
	}

	@Autowired
	private EmploymentService employmentService;

	@Autowired
	private TeacherService teacherService;

	@Autowired
	private AcademicDegreeRepository degreeRepository;

	@Autowired
	private OrganizationalUnitRepository unitRepository;

	@Autowired
	private PositionRepository positionRepository;

	@Autowired
	private EmploymentRepository employmentRepository;

	@Autowired
	private TeacherRepository teacherRepository;

	@PersistenceContext
	private EntityManager entityManager;

	@Test
	@DisplayName("Ending old PRIMARY employment and starting new one updates teacher list position")
	void positionChangeUpdatesTeacherListFromChangeDate() {
		AcademicDegree doctor = degreeRepository.findByCode("DR").orElseThrow();
		Position assistant = positionRepository.findByCode("ASYSTENT").orElseThrow();
		Position adjunct = positionRepository.findByCode("ADIUNKT").orElseThrow();
		OrganizationalUnit unit = unitRepository.save(
				new OrganizationalUnit(UnitType.FACULTY, "Faculty SF38", null));

		TeacherDetail teacher = teacherService.createTeacher(
				new CreateTeacherRequest("Jan", "Kowalski", "sf38.pos@test.example", doctor.getId(), null));

		TeacherEmploymentItem first = employmentService.createEmployment(teacher.id(), new CreateEmploymentRequest(
				unit.getId(), assistant.getId(), EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY,
				new BigDecimal("1.00"), LocalDate.of(2020, 10, 1), null));

		// Overlapping PRIMARY rejected with 409
		assertThatThrownBy(() -> employmentService.createEmployment(teacher.id(), new CreateEmploymentRequest(
				unit.getId(), adjunct.getId(), EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY,
				new BigDecimal("1.00"), LocalDate.of(2026, 11, 20), null)))
				.isInstanceOf(ApplicationException.class)
				.extracting("errorCode")
				.isEqualTo(ErrorCode.CONFLICT);

		// End old employment on 2026-11-19 and start new one on 2026-11-20 (today)
		employmentService.endEmployment(first.id(), new EndEmploymentRequest(LocalDate.of(2026, 11, 19)));
		employmentService.createEmployment(teacher.id(), new CreateEmploymentRequest(
				unit.getId(), adjunct.getId(), EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY,
				new BigDecimal("1.00"), LocalDate.of(2026, 11, 20), null));

		// SECONDARY at the same time is allowed
		employmentService.createEmployment(teacher.id(), new CreateEmploymentRequest(
				unit.getId(), adjunct.getId(), EmployeeGroup.TEACHING, EmploymentType.SECONDARY,
				new BigDecimal("0.50"), LocalDate.of(2026, 11, 20), null));

		flushAndClear(entityManager);

		PageResponse<TeacherListItem> list = teacherService.getTeachers(null, null, "sf38.pos", 0, 20, null);
		assertThat(list.content()).hasSize(1);
		assertThat(list.content().getFirst().positionName()).isEqualTo("adiunkt");
		assertThat(employmentService.getTeacherEmployments(teacher.id())).hasSize(3);
	}

	@Test
	@DisplayName("The database rejects overlapping PRIMARY employments written past the service (V12)")
	void databaseRejectsOverlappingPrimaryEmployment() {
		AcademicDegree doctor = degreeRepository.findByCode("DR").orElseThrow();
		Position adjunct = positionRepository.findByCode("ADIUNKT").orElseThrow();
		OrganizationalUnit unit = unitRepository.save(
				new OrganizationalUnit(UnitType.FACULTY, "Faculty SF62", null));
		TeacherDetail created = teacherService.createTeacher(
				new CreateTeacherRequest("Ewa", "Nowak", "sf62.overlap@test.example", doctor.getId(), null));
		Teacher teacher = teacherRepository.findById(created.id()).orElseThrow();

		employmentRepository.saveAndFlush(new Employment(teacher, unit, adjunct,
				EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY,
				new BigDecimal("1.00"), LocalDate.of(2020, 10, 1), LocalDate.of(2026, 9, 30)));
		// A SECONDARY employment in the same period is allowed.
		employmentRepository.saveAndFlush(new Employment(teacher, unit, adjunct,
				EmployeeGroup.TEACHING, EmploymentType.SECONDARY,
				new BigDecimal("0.50"), LocalDate.of(2024, 10, 1), null));

		// Starting on the old end date still overlaps (inclusive bounds), as two concurrent requests could do.
		assertThatThrownBy(() -> employmentRepository.saveAndFlush(new Employment(teacher, unit, adjunct,
				EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY,
				new BigDecimal("1.00"), LocalDate.of(2026, 9, 30), null)))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasMessageContaining("ex_employments_primary_no_overlap");
	}
}
