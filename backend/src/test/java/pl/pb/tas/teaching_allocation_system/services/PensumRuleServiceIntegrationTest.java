package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.ClosePensumRuleRequest;
import pl.pb.tas.teaching_allocation_system.models.CreatePensumRuleRequest;
import pl.pb.tas.teaching_allocation_system.models.PensumRuleResponse;
import pl.pb.tas.teaching_allocation_system.models.entities.PensumRule;
import pl.pb.tas.teaching_allocation_system.models.entities.Position;
import pl.pb.tas.teaching_allocation_system.models.enums.EmployeeGroup;
import pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType;
import pl.pb.tas.teaching_allocation_system.repositories.PensumRuleRepository;
import pl.pb.tas.teaching_allocation_system.repositories.PositionRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verifies V10 seed data, filtering, overlap detection and closing against real PostgreSQL.
 * Requires Docker; without it the class is skipped. Each test is rolled back.
 */
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class PensumRuleServiceIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:15-alpine");

    @Autowired
    private PensumRuleService service;

    @Autowired
    private PositionRepository positionRepository;

    @Autowired
    private PensumRuleRepository pensumRuleRepository;

    private Position position(String code) {
        return positionRepository.findByCode(code).orElseThrow();
    }

    @Test
    @DisplayName("V10 seeds 32 active rules with exactly one rule per combination on today's date")
    void migrationSeedsAllCombinationsWithStatutoryLimits() {
        LocalDate today = LocalDate.now();
        List<PensumRuleResponse> rulesToday = service.getRules(today, null, null, null);

        // 16 (position x group) combinations x 2 employment types = 32 rules
        assertThat(rulesToday).hasSize(32);

        Set<String> uniqueKeys = rulesToday.stream()
                .map(r -> r.positionId() + ":" + r.employeeGroup() + ":" + r.employmentType())
                .collect(Collectors.toSet());
        assertThat(uniqueKeys).hasSize(32);

        // Statutory upper limits (Art. 127(2))
        assertSingleHours(today, "PROFESOR", EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY, "180.00");
        assertSingleHours(today, "PROFESOR", EmployeeGroup.RESEARCH_TEACHING, EmploymentType.SECONDARY, "180.00");
        assertSingleHours(today, "ADIUNKT", EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY, "240.00");
        assertSingleHours(today, "ADIUNKT", EmployeeGroup.TEACHING, EmploymentType.PRIMARY, "360.00");
        assertSingleHours(today, "LEKTOR", EmployeeGroup.TEACHING, EmploymentType.PRIMARY, "540.00");
        assertSingleHours(today, "INSTRUKTOR", EmployeeGroup.TEACHING, EmploymentType.SECONDARY, "540.00");
        assertSingleHours(today, "PROFESOR", EmployeeGroup.RESEARCH, EmploymentType.PRIMARY, "0.00");

        // Before 2024-10-01 no seeded rules are in force
        assertThat(service.getRules(LocalDate.of(2024, 9, 30), null, null, null)).isEmpty();
    }

    @Test
    @DisplayName("Overlapping period returns CONFLICT; closing and creating from next day succeeds")
    void closeAndReplaceRule() {
        Position adiunkt = position("ADIUNKT");
        PensumRuleResponse current = service.getRules(
                LocalDate.of(2026, 1, 1), adiunkt.getId(), EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY)
                .getFirst();

        // Still open -> creating a new rule overlaps -> 409 CONFLICT
        assertThatThrownBy(() -> service.createRule(new CreatePensumRuleRequest(
                adiunkt.getId(), EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY,
                new BigDecimal("210.00"), LocalDate.of(2026, 10, 1), null)))
                .isInstanceOfSatisfying(ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));

        // Close on 2026-09-30
        PensumRuleResponse closed = service.closeRule(
                current.id(), new ClosePensumRuleRequest(LocalDate.of(2026, 9, 30)));
        assertThat(closed.validTo()).isEqualTo(LocalDate.of(2026, 9, 30));

        // Starting on the exact closing day still overlaps (inclusive bounds) -> 409 CONFLICT
        assertThatThrownBy(() -> service.createRule(new CreatePensumRuleRequest(
                adiunkt.getId(), EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY,
                new BigDecimal("210.00"), LocalDate.of(2026, 9, 30), null)))
                .isInstanceOfSatisfying(ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));

        // Starting the next day succeeds
        PensumRuleResponse replacement = service.createRule(new CreatePensumRuleRequest(
                adiunkt.getId(), EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY,
                new BigDecimal("210.00"), LocalDate.of(2026, 10, 1), null));
        assertThat(replacement.annualHours()).isEqualByComparingTo("210.00");

        // History is preserved: old rule on 2026-09-30, new rule on 2026-10-01
        assertThat(service.getRules(LocalDate.of(2026, 9, 30), adiunkt.getId(),
                EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY))
                .extracting(PensumRuleResponse::annualHours)
                .containsExactly(new BigDecimal("240.00"));
        assertThat(service.getRules(LocalDate.of(2026, 10, 1), adiunkt.getId(),
                EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY))
                .extracting(PensumRuleResponse::annualHours)
                .containsExactly(new BigDecimal("210.00"));
    }

    @Test
    @DisplayName("Validation and conflict edge cases: validTo < validFrom, equal dates, already closed, unknown ids")
    void validationEdgeCases() {
        Position lektor = position("LEKTOR");
        PensumRuleResponse current = service.getRules(
                LocalDate.of(2026, 1, 1), lektor.getId(), EmployeeGroup.TEACHING, EmploymentType.PRIMARY)
                .getFirst();

        // validTo before validFrom on create -> VALIDATION_ERROR
        assertThatThrownBy(() -> service.createRule(new CreatePensumRuleRequest(
                lektor.getId(), EmployeeGroup.TEACHING, EmploymentType.PRIMARY,
                new BigDecimal("500.00"), LocalDate.of(2023, 10, 1), LocalDate.of(2023, 9, 30))))
                .isInstanceOfSatisfying(ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR));

        // validTo == validFrom (single-day rule before 2024-10-01) -> allowed
        PensumRuleResponse oneDay = service.createRule(new CreatePensumRuleRequest(
                lektor.getId(), EmployeeGroup.TEACHING, EmploymentType.PRIMARY,
                new BigDecimal("500.00"), LocalDate.of(2024, 9, 30), LocalDate.of(2024, 9, 30)));
        assertThat(oneDay.validFrom()).isEqualTo(oneDay.validTo());

        // Closing with validTo before validFrom -> VALIDATION_ERROR
        assertThatThrownBy(() -> service.closeRule(
                current.id(), new ClosePensumRuleRequest(LocalDate.of(2024, 9, 30))))
                .isInstanceOfSatisfying(ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR));

        // Closing an already closed rule -> CONFLICT
        assertThatThrownBy(() -> service.closeRule(
                oneDay.id(), new ClosePensumRuleRequest(LocalDate.of(2024, 9, 30))))
                .isInstanceOfSatisfying(ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));

        // Unknown position -> VALIDATION_ERROR (400), unknown rule id -> NOT_FOUND (404)
        assertThatThrownBy(() -> service.createRule(new CreatePensumRuleRequest(
                999_999L, EmployeeGroup.TEACHING, EmploymentType.PRIMARY,
                new BigDecimal("360.00"), LocalDate.of(2026, 10, 1), null)))
                .isInstanceOfSatisfying(ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR));

        assertThatThrownBy(() -> service.closeRule(
                999_999L, new ClosePensumRuleRequest(LocalDate.of(2026, 9, 30))))
                .isInstanceOfSatisfying(ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    private void assertSingleHours(LocalDate date, String positionCode, EmployeeGroup group,
            EmploymentType type, String expectedHours) {
        Position pos = position(positionCode);
        List<PensumRuleResponse> found = service.getRules(date, pos.getId(), group, type);
        assertThat(found).hasSize(1);
        assertThat(found.getFirst().annualHours()).isEqualByComparingTo(expectedHours);
    }

    @Test
    @DisplayName("The database rejects an overlapping rule written past the service (V12)")
    void databaseRejectsOverlappingRule() {
        // V10 seeds an open-ended ADIUNKT / RESEARCH_TEACHING / PRIMARY rule.
        assertThatThrownBy(() -> pensumRuleRepository.saveAndFlush(new PensumRule(position("ADIUNKT"),
                EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY,
                new BigDecimal("210.00"), LocalDate.of(2030, 10, 1), null)))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ex_pensum_rules_no_overlap");
    }
}
