package pl.pb.tas.teaching_allocation_system.services;

import java.util.List;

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

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.CreateSpecializationRequest;
import pl.pb.tas.teaching_allocation_system.models.CreateTeacherRequest;
import pl.pb.tas.teaching_allocation_system.models.SpecializationResponse;
import pl.pb.tas.teaching_allocation_system.models.TeacherDetail;
import pl.pb.tas.teaching_allocation_system.models.TeacherSpecializationItem;
import pl.pb.tas.teaching_allocation_system.models.TeacherSpecializationRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicDegree;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicDegreeRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static pl.pb.tas.teaching_allocation_system.TestHelper.flushAndClear;

/**
 * Verifies specialization CRUD, duplicate code 409, full replacement of teacher
 * specializations and visibility in TeacherDetail against PostgreSQL.
 */
@SpringBootTest
@ActiveProfiles("dev")
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class SpecializationServiceIntegrationTest {

	@Container
	@ServiceConnection
	static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:15-alpine");

	@Autowired
	private SpecializationService specializationService;

	@Autowired
	private TeacherService teacherService;

	@Autowired
	private AcademicDegreeRepository degreeRepository;

	@PersistenceContext
	private EntityManager entityManager;

	@Test
	@DisplayName("Specializations are created, replaced for a teacher and visible in TeacherDetail")
	void specializationsLifecycleAndTeacherDetails() {
		SpecializationResponse ai = specializationService.createSpecialization(
				new CreateSpecializationRequest("SF48_AI", "Sztuczna inteligencja", "AI/ML"));
		SpecializationResponse db = specializationService.createSpecialization(
				new CreateSpecializationRequest("SF48_DB", "Bazy danych", null));

		assertThatThrownBy(() -> specializationService.createSpecialization(
				new CreateSpecializationRequest("sf48_ai", "Duplikat", null)))
				.isInstanceOf(ApplicationException.class)
				.extracting("errorCode")
				.isEqualTo(ErrorCode.CONFLICT);

		AcademicDegree doctor = degreeRepository.findByCode("DR").orElseThrow();
		TeacherDetail teacher = teacherService.createTeacher(
				new CreateTeacherRequest("Jan", "Kowalski", "sf48.spec@test.example", doctor.getId(), null));

		specializationService.replaceTeacherSpecializations(teacher.id(), List.of(
				new TeacherSpecializationRequest(ai.id(), (short) 3),
				new TeacherSpecializationRequest(db.id(), (short) 2)));
		flushAndClear(entityManager);

		// Replace whole set with just DB at level 1
		List<TeacherSpecializationItem> replaced = specializationService.replaceTeacherSpecializations(
				teacher.id(), List.of(new TeacherSpecializationRequest(db.id(), (short) 1)));
		flushAndClear(entityManager);

		assertThat(replaced).hasSize(1);
		assertThat(replaced.getFirst().code()).isEqualTo("SF48_DB");
		assertThat(replaced.getFirst().level()).isEqualTo((short) 1);

		TeacherDetail detail = teacherService.getTeacher(teacher.id());
		assertThat(detail.specializations()).hasSize(1);
		assertThat(detail.specializations().getFirst().code()).isEqualTo("SF48_DB");
		assertThat(detail.specializations().getFirst().level()).isEqualTo((short) 1);
	}
}
