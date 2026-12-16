package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import pl.pb.tas.teaching_allocation_system.models.CreateEmploymentRequest;
import pl.pb.tas.teaching_allocation_system.models.CreateTeacherDutyRequest;
import pl.pb.tas.teaching_allocation_system.models.CreateTeacherRequest;
import pl.pb.tas.teaching_allocation_system.models.DutyTypeResponse;
import pl.pb.tas.teaching_allocation_system.models.TeacherDetail;
import pl.pb.tas.teaching_allocation_system.models.TeacherDutyResponse;
import pl.pb.tas.teaching_allocation_system.models.TeacherPensumResponse;
import pl.pb.tas.teaching_allocation_system.models.UpdateTeacherDutyRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicDegree;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicYear;
import pl.pb.tas.teaching_allocation_system.models.entities.OrganizationalUnit;
import pl.pb.tas.teaching_allocation_system.models.entities.Position;
import pl.pb.tas.teaching_allocation_system.models.enums.EmployeeGroup;
import pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType;
import pl.pb.tas.teaching_allocation_system.models.enums.UnitType;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicDegreeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicYearRepository;
import pl.pb.tas.teaching_allocation_system.repositories.OrganizationalUnitRepository;
import pl.pb.tas.teaching_allocation_system.repositories.PositionRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static pl.pb.tas.teaching_allocation_system.TestHelper.flushAndClear;

/**
 * Verifies V11 duty_types seed, default reductionHours and automatic pensum
 * recalculation when duties are added, updated or deleted against PostgreSQL.
 */
@SpringBootTest
@ActiveProfiles("dev")
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class TeacherDutyServiceIntegrationTest {

	@Container
	@ServiceConnection
	static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:15-alpine");

	@Autowired
	private DictionaryService dictionaryService;

	@Autowired
	private TeacherDutyService teacherDutyService;

	@Autowired
	private TeacherService teacherService;

	@Autowired
	private EmploymentService employmentService;

	@Autowired
	private PensumService pensumService;

	@Autowired
	private AcademicDegreeRepository degreeRepository;

	@Autowired
	private AcademicYearRepository academicYearRepository;

	@Autowired
	private OrganizationalUnitRepository unitRepository;

	@Autowired
	private PositionRepository positionRepository;

	@PersistenceContext
	private EntityManager entityManager;

	@Test
	@DisplayName("Seeded duty types provide defaults and duty changes automatically recalculate effective pensum")
	void dutyChangesRecalculateEffectivePensum() {
		DutyTypeResponse headOfDept = dictionaryService.getDutyTypes().stream()
				.filter(d -> d.code().equals("HEAD_OF_DEPARTMENT"))
				.findFirst()
				.orElseThrow();
		assertThat(headOfDept.defaultReductionHours()).isEqualByComparingTo("45.00");

		AcademicDegree doctor = degreeRepository.findByCode("DR").orElseThrow();
		Position adjunct = positionRepository.findByCode("ADIUNKT").orElseThrow();
		OrganizationalUnit unit = unitRepository.save(
				new OrganizationalUnit(UnitType.FACULTY, "Faculty SF47", null));
		AcademicYear year = academicYearRepository.save(
				new AcademicYear("2030/2031", LocalDate.of(2030, 10, 1), LocalDate.of(2031, 9, 30)));

		TeacherDetail teacher = teacherService.createTeacher(
				new CreateTeacherRequest("Jan", "Kowalski", "sf47.duty@test.example", doctor.getId(), null));
		employmentService.createEmployment(teacher.id(), new CreateEmploymentRequest(
				unit.getId(), adjunct.getId(), EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY,
				new BigDecimal("1.00"), LocalDate.of(2025, 10, 1), null));

		TeacherPensumResponse initial = pensumService.recalculateTeacher(teacher.id(), year.getId());
		assertThat(initial.baseHours()).isEqualByComparingTo("240.00");
		assertThat(initial.effectiveHours()).isEqualByComparingTo("240.00");

		// Add duty without reductionHours -> uses default 45.00 -> effective drops to 195.00
		TeacherDutyResponse added = teacherDutyService.createDuty(teacher.id(), new CreateTeacherDutyRequest(
				year.getId(), headOfDept.id(), null, "  Katedra "));
		flushAndClear(entityManager);

		assertThat(added.reductionHours()).isEqualByComparingTo("45.00");
		assertThat(added.note()).isEqualTo("Katedra");
		TeacherPensumResponse afterAdd = pensumService.getPensum(teacher.id(), year.getId());
		assertThat(afterAdd.stale()).isFalse();
		assertThat(afterAdd.reductionHours()).isEqualByComparingTo("45.00");
		assertThat(afterAdd.effectiveHours()).isEqualByComparingTo("195.00");

		// Update duty to 60.00 -> effective drops to 180.00
		teacherDutyService.updateDuty(added.id(), new UpdateTeacherDutyRequest(
				year.getId(), headOfDept.id(), new BigDecimal("60.00"), "Updated"));
		flushAndClear(entityManager);

		TeacherPensumResponse afterUpdate = pensumService.getPensum(teacher.id(), year.getId());
		assertThat(afterUpdate.effectiveHours()).isEqualByComparingTo("180.00");

		// Delete duty -> effective returns to 240.00
		teacherDutyService.deleteDuty(added.id());
		flushAndClear(entityManager);

		TeacherPensumResponse afterDelete = pensumService.getPensum(teacher.id(), year.getId());
		assertThat(afterDelete.reductionHours()).isEqualByComparingTo("0.00");
		assertThat(afterDelete.effectiveHours()).isEqualByComparingTo("240.00");
	}
}
