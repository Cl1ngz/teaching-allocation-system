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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.CreateTeacherRequest;
import pl.pb.tas.teaching_allocation_system.models.PageResponse;
import pl.pb.tas.teaching_allocation_system.models.TeacherDetail;
import pl.pb.tas.teaching_allocation_system.models.TeacherListItem;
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
import pl.pb.tas.teaching_allocation_system.repositories.OrganizationalUnitRepository;
import pl.pb.tas.teaching_allocation_system.repositories.PositionRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static pl.pb.tas.teaching_allocation_system.TestHelper.flushAndClear;

/**
 * Verifies teacher CRUD, email normalization, uniqueness, deactivation and
 * list filters against real PostgreSQL. Requires Docker; without it the class
 * is skipped. Each test is rolled back.
 */
@SpringBootTest
@ActiveProfiles("dev")
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class TeacherServiceIntegrationTest {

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
	private TeacherService teacherService;

	@Autowired
	private TeacherRepository teacherRepository;

	@Autowired
	private AcademicDegreeRepository degreeRepository;

	@Autowired
	private OrganizationalUnitRepository unitRepository;

	@Autowired
	private PositionRepository positionRepository;

	@Autowired
	private EmploymentRepository employmentRepository;

	@PersistenceContext
	private EntityManager entityManager;

	@Test
	@DisplayName("Added teacher appears in list and details with empty current unit")
	void createdTeacherAppearsInListAndDetails() {
		AcademicDegree doctor = degreeRepository.findByCode("DR").orElseThrow();

		TeacherDetail created = teacherService.createTeacher(
				new CreateTeacherRequest(" Jan ", " Kowalski ", " Jan.Kowalski@Test.Example ", doctor.getId(), " SF37-1 "));
		flushAndClear(entityManager);

		assertThat(created.firstName()).isEqualTo("Jan");
		assertThat(created.lastName()).isEqualTo("Kowalski");
		assertThat(created.email()).isEqualTo("jan.kowalski@test.example");
		assertThat(created.usosId()).isEqualTo("SF37-1");
		assertThat(created.currentUnitId()).isNull();
		assertThat(created.currentUnitName()).isNull();
		assertThat(created.employments()).isEmpty();

		TeacherDetail details = teacherService.getTeacher(created.id());
		assertThat(details.id()).isEqualTo(created.id());
		assertThat(details.currentUnitId()).isNull();
		assertThat(details.degreeCode()).isEqualTo("DR");

		PageResponse<TeacherListItem> list = teacherService.getTeachers(null, null, "kowalski", 0, 20, null);
		assertThat(list.content()).extracting(TeacherListItem::id).contains(created.id());
	}

	@Test
	@DisplayName("Duplicate email differing only in case throws 409 CONFLICT")
	void duplicateEmailCaseInsensitiveRejectedWithConflict() {
		AcademicDegree doctor = degreeRepository.findByCode("DR").orElseThrow();
		teacherService.createTeacher(
				new CreateTeacherRequest("Jan", "Kowalski", "dup.user@test.example", doctor.getId(), null));
		entityManager.flush();

		assertThatThrownBy(() -> teacherService.createTeacher(
				new CreateTeacherRequest("Anna", "Nowak", "DUP.USER@TEST.EXAMPLE", doctor.getId(), null)))
				.isInstanceOf(ApplicationException.class)
				.extracting("errorCode")
				.isEqualTo(ErrorCode.CONFLICT);
	}

	@Test
	@DisplayName("Non-existent degree throws 400 VALIDATION_ERROR with academicDegreeId field error")
	void nonExistentDegreeRejectedWithFieldError() {
		assertThatThrownBy(() -> teacherService.createTeacher(
				new CreateTeacherRequest("Jan", "Kowalski", "missing.deg@test.example", 999999L, null)))
				.isInstanceOf(ApplicationException.class)
				.satisfies(ex -> {
					ApplicationException appEx = (ApplicationException) ex;
					assertThat(appEx.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
					assertThat(appEx.getFieldErrors()).extracting("field").contains("academicDegreeId");
				});
	}

	@Test
	@DisplayName("Deactivating sets active=false and active=true filter hides teacher")
	void deactivateHidesFromActiveFilterAndActivateRestores() {
		AcademicDegree doctor = degreeRepository.findByCode("DR").orElseThrow();
		TeacherDetail created = teacherService.createTeacher(
				new CreateTeacherRequest("Ewa", "Testowa", "ewa.deact@test.example", doctor.getId(), null));

		TeacherDetail deactivated = teacherService.setActive(created.id(), false);
		assertThat(deactivated.active()).isFalse();

		PageResponse<TeacherListItem> onlyActive = teacherService.getTeachers(true, null, "ewa.deact", 0, 20, null);
		assertThat(onlyActive.content()).isEmpty();

		PageResponse<TeacherListItem> onlyInactive = teacherService.getTeachers(false, null, "ewa.deact", 0, 20, null);
		assertThat(onlyInactive.content()).extracting(TeacherListItem::id).containsExactly(created.id());

		TeacherDetail activated = teacherService.setActive(created.id(), true);
		assertThat(activated.active()).isTrue();
	}

	@Test
	@DisplayName("Search q=kowal matches lastName Kowalski and email starting with kowalska")
	void searchMatchesNameAndEmailCaseInsensitively() {
		AcademicDegree doctor = degreeRepository.findByCode("DR").orElseThrow();
		TeacherDetail kowalski = teacherService.createTeacher(
				new CreateTeacherRequest("Jan", "Kowalski", "jan.k@test.example", doctor.getId(), null));
		TeacherDetail kowalskaEmail = teacherService.createTeacher(
				new CreateTeacherRequest("Anna", "Nowak", "kowalska.anna@test.example", doctor.getId(), null));
		TeacherDetail other = teacherService.createTeacher(
				new CreateTeacherRequest("Piotr", "Zielinski", "piotr.z@test.example", doctor.getId(), null));

		PageResponse<TeacherListItem> result = teacherService.getTeachers(null, null, "kowal", 0, 50, null);
		assertThat(result.content()).extracting(TeacherListItem::id)
				.contains(kowalski.id(), kowalskaEmail.id())
				.doesNotContain(other.id());
	}

	@Test
	@DisplayName("unitId filter and details use current primary employment")
	void unitIdFilterAndDetailsUseCurrentPrimaryEmployment() {
		AcademicDegree doctor = degreeRepository.findByCode("DR").orElseThrow();
		Position adjunct = positionRepository.findByCode("ADIUNKT").orElseThrow();
		OrganizationalUnit faculty = unitRepository.save(
				new OrganizationalUnit(UnitType.FACULTY, "Test Faculty SF37", null));
		OrganizationalUnit deptA = unitRepository.save(
				new OrganizationalUnit(UnitType.DEPARTMENT, "Test Dept A SF37", faculty));
		OrganizationalUnit deptB = unitRepository.save(
				new OrganizationalUnit(UnitType.DEPARTMENT, "Test Dept B SF37", faculty));

		TeacherDetail tA = teacherService.createTeacher(
				new CreateTeacherRequest("Adam", "Alpha", "adam.sf37@test.example", doctor.getId(), null));
		Teacher teacherA = teacherRepository.findById(tA.id()).orElseThrow();
		employmentRepository.save(new Employment(
				teacherA, deptA, adjunct, EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY,
				new BigDecimal("1.00"), LocalDate.of(2020, 10, 1), null));
		employmentRepository.save(new Employment(
				teacherA, deptB, adjunct, EmployeeGroup.TEACHING, EmploymentType.SECONDARY,
				new BigDecimal("0.50"), LocalDate.of(2024, 10, 1), null));

		flushAndClear(entityManager);

		TeacherDetail detail = teacherService.getTeacher(tA.id());
		assertThat(detail.currentUnitId()).isEqualTo(deptA.getId());
		assertThat(detail.currentUnitName()).isEqualTo("Test Dept A SF37");
		assertThat(detail.currentPositionName()).isEqualTo("adiunkt");
		assertThat(detail.employments()).hasSize(2);

		PageResponse<TeacherListItem> byDeptA = teacherService.getTeachers(null, deptA.getId(), null, 0, 20, null);
		assertThat(byDeptA.content()).extracting(TeacherListItem::id).containsExactly(tA.id());

		PageResponse<TeacherListItem> byDeptB = teacherService.getTeachers(null, deptB.getId(), null, 0, 20, null);
		assertThat(byDeptB.content()).isEmpty();

		TeacherDetail updated = teacherService.updateTeacher(
				tA.id(), new UpdateTeacherRequest("Adam", "Beta", "adam.beta@test.example", doctor.getId(), "SF37-U"));
		assertThat(updated.lastName()).isEqualTo("Beta");
		assertThat(updated.usosId()).isEqualTo("SF37-U");
	}
}
