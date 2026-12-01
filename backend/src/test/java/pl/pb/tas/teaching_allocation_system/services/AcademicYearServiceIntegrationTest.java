package pl.pb.tas.teaching_allocation_system.services;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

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

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.AcademicYearRequest;
import pl.pb.tas.teaching_allocation_system.models.AcademicYearResponse;
import pl.pb.tas.teaching_allocation_system.models.SemesterRequest;
import pl.pb.tas.teaching_allocation_system.models.SemesterResponse;
import pl.pb.tas.teaching_allocation_system.models.enums.Term;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The calendar rules against a real PostgreSQL (overlap queries, unique constraints).
 * The clock is fixed at 2026-11-20. Requires Docker; without it the class is skipped.
 * Each test runs in a transaction that is rolled back.
 */
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class AcademicYearServiceIntegrationTest {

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
    private AcademicYearService service;

    private AcademicYearResponse createYear2026() {
        return service.createAcademicYear(new AcademicYearRequest(
                "2026/2027", LocalDate.of(2026, 10, 1), LocalDate.of(2027, 9, 30)));
    }

    @Test
    @DisplayName("A created year with two semesters is the current year on 2026-11-20")
    void createdYearIsCurrent() {
        AcademicYearResponse year = createYear2026();
        service.addSemester(year.id(), new SemesterRequest(Term.WINTER,
                LocalDate.of(2026, 10, 1), LocalDate.of(2027, 2, 14)));
        service.addSemester(year.id(), new SemesterRequest(Term.SUMMER,
                LocalDate.of(2027, 2, 15), LocalDate.of(2027, 9, 30)));

        AcademicYearResponse current = service.getCurrentAcademicYear();

        assertThat(current.label()).isEqualTo("2026/2027");
        assertThat(current.semesters()).extracting(SemesterResponse::term)
                .containsExactly(Term.WINTER, Term.SUMMER);
    }

    @Test
    @DisplayName("Overlapping and duplicate years return CONFLICT, the next adjacent year is accepted")
    void yearRules() {
        createYear2026();

        assertThatThrownBy(() -> service.createAcademicYear(new AcademicYearRequest(
                "2026/2027", LocalDate.of(2030, 10, 1), LocalDate.of(2031, 9, 30))))
                .isInstanceOfSatisfying(ApplicationException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));

        // Starts on the last day of 2026/2027: borders are included, so it overlaps.
        assertThatThrownBy(() -> service.createAcademicYear(new AcademicYearRequest(
                "2027/2028", LocalDate.of(2027, 9, 30), LocalDate.of(2028, 9, 30))))
                .isInstanceOfSatisfying(ApplicationException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));

        AcademicYearResponse next = service.createAcademicYear(new AcademicYearRequest(
                "2027/2028", LocalDate.of(2027, 10, 1), LocalDate.of(2028, 9, 30)));
        assertThat(next.label()).isEqualTo("2027/2028");
    }

    @Test
    @DisplayName("Years are listed newest first, each with its own semesters")
    void listsNewestFirst() {
        AcademicYearResponse first = createYear2026();
        service.addSemester(first.id(), new SemesterRequest(Term.WINTER,
                LocalDate.of(2026, 10, 1), LocalDate.of(2027, 2, 14)));
        service.createAcademicYear(new AcademicYearRequest(
                "2027/2028", LocalDate.of(2027, 10, 1), LocalDate.of(2028, 9, 30)));

        List<AcademicYearResponse> years = service.getAcademicYears();

        assertThat(years).extracting(AcademicYearResponse::label).containsSequence("2027/2028", "2026/2027");
        assertThat(years.get(0).semesters()).isEmpty();
        assertThat(years.get(1).semesters()).hasSize(1);
    }

    @Test
    @DisplayName("Semester rules: duplicate term, overlap and range are checked against stored data")
    void semesterRules() {
        AcademicYearResponse year = createYear2026();
        service.addSemester(year.id(), new SemesterRequest(Term.WINTER,
                LocalDate.of(2026, 10, 1), LocalDate.of(2027, 2, 14)));

        assertThatThrownBy(() -> service.addSemester(year.id(), new SemesterRequest(Term.WINTER,
                LocalDate.of(2027, 3, 1), LocalDate.of(2027, 6, 30))))
                .isInstanceOfSatisfying(ApplicationException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));

        assertThatThrownBy(() -> service.addSemester(year.id(), new SemesterRequest(Term.SUMMER,
                LocalDate.of(2027, 2, 1), LocalDate.of(2027, 9, 30))))
                .isInstanceOfSatisfying(ApplicationException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));

        assertThatThrownBy(() -> service.addSemester(year.id(), new SemesterRequest(Term.SUMMER,
                LocalDate.of(2027, 2, 15), LocalDate.of(2027, 10, 15))))
                .isInstanceOfSatisfying(ApplicationException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR));
    }
}
