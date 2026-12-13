package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.PersistenceContext;

import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import pl.pb.tas.teaching_allocation_system.models.PensumRecalculationResult;
import pl.pb.tas.teaching_allocation_system.models.PensumWarning;
import pl.pb.tas.teaching_allocation_system.models.TeacherPensumResponse;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicDegree;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicYear;
import pl.pb.tas.teaching_allocation_system.models.entities.DutyType;
import pl.pb.tas.teaching_allocation_system.models.entities.Employment;
import pl.pb.tas.teaching_allocation_system.models.entities.OrganizationalUnit;
import pl.pb.tas.teaching_allocation_system.models.entities.Position;
import pl.pb.tas.teaching_allocation_system.models.entities.Teacher;
import pl.pb.tas.teaching_allocation_system.models.entities.TeacherDuty;
import pl.pb.tas.teaching_allocation_system.models.entities.TeacherPensum;
import pl.pb.tas.teaching_allocation_system.models.enums.DutyCategory;
import pl.pb.tas.teaching_allocation_system.models.enums.EmployeeGroup;
import pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType;
import pl.pb.tas.teaching_allocation_system.models.enums.PensumWarningType;
import pl.pb.tas.teaching_allocation_system.models.enums.UnitType;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicDegreeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicYearRepository;
import pl.pb.tas.teaching_allocation_system.repositories.DutyTypeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.EmploymentRepository;
import pl.pb.tas.teaching_allocation_system.repositories.OrganizationalUnitRepository;
import pl.pb.tas.teaching_allocation_system.repositories.PositionRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherDutyRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherPensumRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static pl.pb.tas.teaching_allocation_system.TestHelper.flushAndClear;
import static pl.pb.tas.teaching_allocation_system.TestHelper.statistics;

/**
 * Pensum calculation against real PostgreSQL: rules from migration V10, the
 * findOverlapping query, the generated effective_hours column and the single
 * snapshot row per teacher and year. Uses its own academic year 2040/2041 and
 * relative assertions, so the dev sample data (when the dev profile is on) does
 * not change the result. Requires Docker; without it the class is skipped.
 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class PensumServiceIntegrationTest {

	private static final Instant NOW = Instant.parse("2026-12-07T17:00:00Z");

	@Container
	@ServiceConnection
	static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:15-alpine");

	@TestConfiguration
	static class FixedClockConfig {

		@Bean
		@Primary
		Clock fixedClock() {
			return Clock.fixed(NOW, ZoneOffset.UTC);
		}
	}

	@Autowired private PensumService pensumService;
	@Autowired private TeacherRepository teacherRepository;
	@Autowired private AcademicYearRepository yearRepository;
	@Autowired private AcademicDegreeRepository degreeRepository;
	@Autowired private PositionRepository positionRepository;
	@Autowired private OrganizationalUnitRepository unitRepository;
	@Autowired private EmploymentRepository employmentRepository;
	@Autowired private DutyTypeRepository dutyTypeRepository;
	@Autowired private TeacherDutyRepository dutyRepository;
	@Autowired private TeacherPensumRepository pensumRepository;

	@Autowired private EntityManagerFactory entityManagerFactory;

	@PersistenceContext
	private EntityManager entityManager;

	private AcademicYear year;
	private OrganizationalUnit unit;
	private Position assistant;
	private Position adjunct;
	private Teacher fullTime;
	private Teacher positionChange;
	private Teacher withoutEmployment;

	@BeforeEach
	void setUp() {
		AcademicDegree doctor = degreeRepository.findByCode("DR").orElseThrow();
		assistant = positionRepository.findByCode("ASYSTENT").orElseThrow();
		adjunct = positionRepository.findByCode("ADIUNKT").orElseThrow();
		unit = unitRepository.save(new OrganizationalUnit(UnitType.FACULTY, "Wydzial SF-40", null));
		// 2040-10-01 .. 2041-09-30: 365 days.
		year = yearRepository.save(new AcademicYear("2040/2041", LocalDate.of(2040, 10, 1), LocalDate.of(2041, 9, 30)));

		fullTime = teacherRepository.save(new Teacher(doctor, "Anna", "Pensum-Test", "anna.sf40@test.example"));
		positionChange = teacherRepository.save(new Teacher(doctor, "Bartosz", "Pensum-Test", "bartosz.sf40@test.example"));
		withoutEmployment = teacherRepository.save(new Teacher(doctor, "Celina", "Pensum-Test", "celina.sf40@test.example"));

		// Rules from V10: ADIUNKT and ASYSTENT RESEARCH_TEACHING = 240 h, ADIUNKT TEACHING = 360 h.
		employmentRepository.save(new Employment(fullTime, unit, adjunct, EmployeeGroup.RESEARCH_TEACHING,
				EmploymentType.PRIMARY, new BigDecimal("1.00"), LocalDate.of(2030, 10, 1), null));
		// Ended before the year: must not be counted.
		employmentRepository.save(new Employment(positionChange, unit, assistant, EmployeeGroup.RESEARCH_TEACHING,
				EmploymentType.SECONDARY, new BigDecimal("0.50"), LocalDate.of(2030, 10, 1), LocalDate.of(2040, 9, 30)));
		// 2040-10-01 .. 2041-03-31 = 182 days, then 183 days on another position and group.
		employmentRepository.save(new Employment(positionChange, unit, assistant, EmployeeGroup.RESEARCH_TEACHING,
				EmploymentType.PRIMARY, new BigDecimal("1.00"), LocalDate.of(2035, 10, 1), LocalDate.of(2041, 3, 31)));
		employmentRepository.save(new Employment(positionChange, unit, adjunct, EmployeeGroup.TEACHING,
				EmploymentType.PRIMARY, new BigDecimal("1.00"), LocalDate.of(2041, 4, 1), null));

		DutyType dean = dutyTypeRepository.save(
				new DutyType("SF40-DEAN", "Prodziekan (test)", DutyCategory.ADMINISTRATIVE, new BigDecimal("30.00")));
		dutyRepository.save(new TeacherDuty(fullTime, year, dean, new BigDecimal("30.00")));

		flushAndClear(entityManager);
	}

	@Test
	@DisplayName("findOverlapping returns only employments overlapping the year, oldest first")
	void findOverlappingSkipsEmploymentsOutsideTheYear() {
		List<Employment> employments = employmentRepository.findOverlapping(
				positionChange.getId(), year.getStartDate(), year.getEndDate());

		assertThat(employments).extracting(e -> e.getPosition().getCode(), Employment::getValidFrom)
				.containsExactly(
						tuple("ASYSTENT", LocalDate.of(2035, 10, 1)),
						tuple("ADIUNKT", LocalDate.of(2041, 4, 1)));
	}

	@Test
	@DisplayName("Position change: sum proportional to days; reductions and effective_hours from the database")
	void recalculatesOneTeacher() {
		TeacherPensumResponse changed = pensumService.recalculateTeacher(positionChange.getId(), year.getId());
		TeacherPensumResponse full = pensumService.recalculateTeacher(fullTime.getId(), year.getId());

		// 240 x 182/365 + 360 x 183/365 = 300.16
		assertThat(changed.baseHours()).isEqualByComparingTo("300.16");
		assertThat(changed.employments()).hasSize(2);
		assertThat(full.baseHours()).isEqualByComparingTo("240.00");
		assertThat(full.reductionHours()).isEqualByComparingTo("30.00");
		assertThat(full.effectiveHours()).isEqualByComparingTo("210.00");
		assertThat(full.calculatedAt()).isEqualTo(NOW);
	}

	@Test
	@DisplayName("Recalculating again overwrites the snapshot: still one row for the teacher and year")
	void recalculationKeepsOneRow() {
		pensumService.recalculateTeacher(fullTime.getId(), year.getId());
		flushAndClear(entityManager);

		// Reduction grows from 30 to 50 h before the second run.
		DutyType dean = dutyTypeRepository.findByCode("SF40-DEAN").orElseThrow();
		dutyRepository.save(new TeacherDuty(teacherRepository.getReferenceById(fullTime.getId()),
				yearRepository.getReferenceById(year.getId()), dean, new BigDecimal("20.00")));
		flushAndClear(entityManager);

		TeacherPensumResponse second = pensumService.recalculateTeacher(fullTime.getId(), year.getId());
		flushAndClear(entityManager);

		long rows = pensumRepository.findAll().stream()
				.filter(p -> p.getTeacher().getId().equals(fullTime.getId())
						&& p.getAcademicYear().getId().equals(year.getId()))
				.count();
		assertThat(rows).isEqualTo(1);
		assertThat(second.reductionHours()).isEqualByComparingTo("50.00");
		TeacherPensum saved = pensumRepository.findByTeacherIdAndAcademicYearId(fullTime.getId(), year.getId())
				.orElseThrow();
		assertThat(saved.getEffectiveHours()).isEqualByComparingTo("190.00");
	}

	@Test
	@DisplayName("Whole year: teacher without employment is skipped with a warning, the others are saved")
	void recalculatesWholeYear() {
		PensumRecalculationResult result = pensumService.recalculateYear(year.getId());
		flushAndClear(entityManager);

		assertThat(result.recalculatedCount()).isGreaterThanOrEqualTo(2);
		assertThat(result.warnings())
				.extracting(PensumWarning::teacherId, PensumWarning::type)
				.contains(tuple(withoutEmployment.getId(), PensumWarningType.NO_EMPLOYMENT));
		assertThat(pensumRepository.findByTeacherIdAndAcademicYearId(fullTime.getId(), year.getId())).isPresent();
		assertThat(pensumRepository.findByTeacherIdAndAcademicYearId(positionChange.getId(), year.getId())).isPresent();
		assertThat(pensumRepository.findByTeacherIdAndAcademicYearId(withoutEmployment.getId(), year.getId())).isEmpty();
	}

	@Test
	@DisplayName("Whole year: the query count does not grow with the number of teachers; results match per teacher")
	void yearRecalculationQueryCountDoesNotScale() {
		Statistics statistics = statistics(entityManagerFactory);
		statistics.clear();
		pensumService.recalculateYear(year.getId());
		long queriesBefore = statistics.getPrepareStatementCount();
		flushAndClear(entityManager);

		// Five more teachers, each with an employment and a duty reduction.
		AcademicDegree doctor = degreeRepository.findByCode("DR").orElseThrow();
		DutyType dean = dutyTypeRepository.findByCode("SF40-DEAN").orElseThrow();
		List<Long> added = new ArrayList<>();
		for (int i = 0; i < 5; i++) {
			Teacher teacher = teacherRepository.save(new Teacher(doctor, "Nauczyciel" + i, "Pensum-Test",
					"n" + i + ".sf61@test.example"));
			employmentRepository.save(new Employment(teacher, unitRepository.getReferenceById(unit.getId()),
					positionRepository.getReferenceById(adjunct.getId()), EmployeeGroup.RESEARCH_TEACHING,
					EmploymentType.PRIMARY, new BigDecimal("0.50"), LocalDate.of(2040, 10, 1), null));
			dutyRepository.save(new TeacherDuty(teacher, yearRepository.getReferenceById(year.getId()), dean,
					new BigDecimal("10.00")));
			added.add(teacher.getId());
		}
		flushAndClear(entityManager);

		statistics.clear();
		PensumRecalculationResult result = pensumService.recalculateYear(year.getId());
		long queriesAfter = statistics.getPrepareStatementCount();
		flushAndClear(entityManager);

		// The snapshots are written by one JDBC statement outside these statistics; the reads are counted.
		assertThat(queriesAfter).isEqualTo(queriesBefore);
		assertThat(result.recalculatedCount()).isGreaterThanOrEqualTo(7);

		// The bulk run gives the same totals as the per-teacher calculation, so no snapshot is stale;
		// the earlier rows were overwritten, not duplicated.
		for (Long teacherId : added) {
			TeacherPensumResponse pensum = pensumService.getPensum(teacherId, year.getId());
			assertThat(pensum.stale()).isFalse();
			assertThat(pensum.baseHours()).isEqualByComparingTo("120.00");
			assertThat(pensum.effectiveHours()).isEqualByComparingTo("110.00");
			assertThat(pensum.calculatedAt()).isEqualTo(NOW);
		}
		assertThat(pensumService.getPensum(fullTime.getId(), year.getId()).stale()).isFalse();
		assertThat(pensumService.getPensum(positionChange.getId(), year.getId()).stale()).isFalse();
		assertThat(pensumRepository.findAll().stream()
				.filter(p -> p.getTeacher().getId().equals(fullTime.getId())
						&& p.getAcademicYear().getId().equals(year.getId()))
				.count()).isEqualTo(1);
	}

	@Test
	@DisplayName("GET shows the snapshot and becomes stale after the employment data changes")
	void getShowsStaleSnapshot() {
		pensumService.recalculateTeacher(fullTime.getId(), year.getId());
		flushAndClear(entityManager);
		assertThat(pensumService.getPensum(fullTime.getId(), year.getId()).stale()).isFalse();

		Teacher teacher = teacherRepository.getReferenceById(fullTime.getId());
		employmentRepository.save(new Employment(teacher, unitRepository.getReferenceById(unit.getId()),
				positionRepository.getReferenceById(adjunct.getId()), EmployeeGroup.TEACHING,
				EmploymentType.SECONDARY, new BigDecimal("0.50"), LocalDate.of(2040, 10, 1), null));
		flushAndClear(entityManager);

		TeacherPensumResponse response = pensumService.getPensum(fullTime.getId(), year.getId());
		assertThat(response.stale()).isTrue();
		assertThat(response.baseHours()).isEqualByComparingTo("240.00");
		assertThat(response.employments()).hasSize(2);
	}
}
