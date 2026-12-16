package pl.pb.tas.teaching_allocation_system.services;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.PersistenceContext;

import org.hibernate.stat.Statistics;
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
import pl.pb.tas.teaching_allocation_system.models.CreateOrganizationalUnitRequest;
import pl.pb.tas.teaching_allocation_system.models.OrganizationalUnitDetail;
import pl.pb.tas.teaching_allocation_system.models.OrganizationalUnitNode;
import pl.pb.tas.teaching_allocation_system.models.UpdateOrganizationalUnitRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.OrganizationalUnit;
import pl.pb.tas.teaching_allocation_system.models.enums.UnitType;
import pl.pb.tas.teaching_allocation_system.repositories.OrganizationalUnitRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static pl.pb.tas.teaching_allocation_system.TestHelper.flushAndClear;
import static pl.pb.tas.teaching_allocation_system.TestHelper.statistics;

/**
 * Verifies organizational unit hierarchy rules, single-query tree loading,
 * cycle detection, deactivation guards and dev sample data against real PostgreSQL.
 * Requires Docker; without it the class is skipped. Each test is rolled back.
 */
@SpringBootTest(properties = {
        "spring.jpa.properties.hibernate.generate_statistics=true",
        "spring.flyway.locations=classpath:db/migration,classpath:db/dev-data"
})
@ActiveProfiles("dev")
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class OrganizationalUnitServiceIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:15-alpine");

    @TestConfiguration
    static class FixedClockConfig {

        @Bean
        @Primary
        Clock fixedClock() {
            return Clock.fixed(Instant.parse("2026-12-06T10:00:00Z"), ZoneOffset.UTC);
        }
    }

    @Autowired
    private OrganizationalUnitService service;

    @Autowired
    private OrganizationalUnitRepository unitRepository;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @PersistenceContext
    private EntityManager entityManager;

    private OrganizationalUnit unitByUsos(String usosId) {
        return unitRepository.findByUsosId(usosId).orElseThrow();
    }

    @Test
    @DisplayName("Dev data tree returns 2 faculties with nested departments and divisions in a single SQL query")
    void devDataTreeBuiltInSingleQuery() {
        flushAndClear(entityManager);

        Statistics statistics = statistics(entityManagerFactory);
        statistics.clear();

        List<OrganizationalUnitNode> tree = service.getUnits("tree", null, null);

        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1L);
        assertThat(tree).extracting(OrganizationalUnitNode::name)
                .containsExactly("Wydział Elektryczny", "Wydział Informatyki");

        OrganizationalUnitNode we = tree.get(0);
        assertThat(we.children()).extracting(OrganizationalUnitNode::name)
                .containsExactly("Katedra Automatyki");
        assertThat(we.children().getFirst().children()).isEmpty();

        OrganizationalUnitNode wi = tree.get(1);
        assertThat(wi.children()).extracting(OrganizationalUnitNode::name)
                .containsExactly("Katedra Oprogramowania", "Katedra Systemów Informatycznych");
        assertThat(wi.children().get(0).children()).extracting(OrganizationalUnitNode::name)
                .containsExactly("Zakład Baz Danych", "Zakład Inżynierii Oprogramowania");
        assertThat(wi.children().get(1).children()).isEmpty();

        // Flat view returns all 7 dev units with parentId and without children
        List<OrganizationalUnitNode> flat = service.getUnits("flat", null, null);
        assertThat(flat).hasSize(7);
        assertThat(flat).allSatisfy(node -> assertThat(node.children()).isNull());

        // The type and active filters run in the same single query (SF-62)
        statistics.clear();
        List<OrganizationalUnitNode> divisions = service.getUnits("flat", UnitType.DIVISION, true);
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1L);
        assertThat(divisions).extracting(OrganizationalUnitNode::name)
                .containsExactly("Zakład Baz Danych", "Zakład Inżynierii Oprogramowania");
        assertThat(service.getUnits("flat", null, false)).isEmpty();
    }

    @Test
    @DisplayName("GET /{id} returns parent summary and counts only current employments on today's date")
    void unitDetailCountsCurrentEmployments() {
        // DEV-K12 has 3 current employments (T05, T06, T11) and 2 ended ones (old T11, T12)
        OrganizationalUnit k12 = unitByUsos("DEV-K12");
        OrganizationalUnitDetail detail = service.getUnit(k12.getId());

        assertThat(detail.name()).isEqualTo("Katedra Systemów Informatycznych");
        assertThat(detail.parent()).isNotNull();
        assertThat(detail.parent().name()).isEqualTo("Wydział Informatyki");
        assertThat(detail.currentEmploymentsCount()).isEqualTo(3L);
    }

    @Test
    @DisplayName("Parent validation: wrong parent type, missing or inactive parent returns 400 VALIDATION_ERROR")
    void validatesParentHierarchy() {
        OrganizationalUnit wi = unitByUsos("DEV-W1");
        OrganizationalUnit z111 = unitByUsos("DEV-Z111");

        // Division directly under faculty -> 400 with message about parent type
        assertThatThrownBy(() -> service.createUnit(new CreateOrganizationalUnitRequest(
                UnitType.DIVISION, "Zakład Błędny", "ZB", wi.getId(), null)))
                .isInstanceOfSatisfying(ApplicationException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                    assertThat(ex.getMessage()).contains("DEPARTMENT").contains("FACULTY");
                });

        // Faculty with a parent -> 400
        assertThatThrownBy(() -> service.createUnit(new CreateOrganizationalUnitRequest(
                UnitType.FACULTY, "Wydział Błędny", null, wi.getId(), null)))
                .isInstanceOfSatisfying(ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR));

        // Department without parent -> 400
        assertThatThrownBy(() -> service.createUnit(new CreateOrganizationalUnitRequest(
                UnitType.DEPARTMENT, "Katedra Sierota", null, null, null)))
                .isInstanceOfSatisfying(ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR));

        // Department under division (other branch, no cycle) -> 400
        assertThatThrownBy(() -> service.createUnit(new CreateOrganizationalUnitRequest(
                UnitType.DEPARTMENT, "Katedra Pod Zakładem", null, z111.getId(), null)))
                .isInstanceOfSatisfying(ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR));

        // Duplicate usosId -> 409 CONFLICT
        assertThatThrownBy(() -> service.createUnit(new CreateOrganizationalUnitRequest(
                UnitType.FACULTY, "Duplikat USOS", null, null, "DEV-W1")))
                .isInstanceOfSatisfying(ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));

        // Parent that does not exist -> 400 VALIDATION_ERROR on parentId
        assertThatThrownBy(() -> service.createUnit(new CreateOrganizationalUnitRequest(
                UnitType.DEPARTMENT, "Katedra Bez Rodzica", null, 999_999L, null)))
                .isInstanceOfSatisfying(ApplicationException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                    assertThat(ex.getFieldErrors()).hasSize(1);
                    assertThat(ex.getFieldErrors().get(0).field()).isEqualTo("parentId");
                    assertThat(ex.getFieldErrors().get(0).code()).isEqualTo("Exists");
                });

        // Inactive parent -> 400 VALIDATION_ERROR on parentId
        OrganizationalUnitDetail closedFaculty = service.createUnit(new CreateOrganizationalUnitRequest(
                UnitType.FACULTY, "Wydział Wygaszony", null, null, null));
        service.deactivateUnit(closedFaculty.id());
        assertThatThrownBy(() -> service.createUnit(new CreateOrganizationalUnitRequest(
                UnitType.DEPARTMENT, "Katedra Pod Nieaktywnym", null, closedFaculty.id(), null)))
                .isInstanceOfSatisfying(ApplicationException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                    assertThat(ex.getFieldErrors()).hasSize(1);
                    assertThat(ex.getFieldErrors().get(0).field()).isEqualTo("parentId");
                    assertThat(ex.getFieldErrors().get(0).code()).isEqualTo("ActiveUnit");
                });
    }

    @Test
    @DisplayName("Moving a department under its own division (cycle) returns 409; moving to another faculty succeeds")
    void cycleDetectionAndReparenting() {
        OrganizationalUnit we = unitByUsos("DEV-W2");
        OrganizationalUnit k11 = unitByUsos("DEV-K11");
        OrganizationalUnit z111 = unitByUsos("DEV-Z111");

        // Moving K11 under its own child Z111 -> 409 CONFLICT (cycle)
        assertThatThrownBy(() -> service.updateUnit(k11.getId(), new UpdateOrganizationalUnitRequest(
                null, k11.getName(), k11.getShortName(), z111.getId(), k11.getUsosId())))
                .isInstanceOfSatisfying(ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));

        // Moving K11 under itself -> 409 CONFLICT
        assertThatThrownBy(() -> service.updateUnit(k11.getId(), new UpdateOrganizationalUnitRequest(
                null, k11.getName(), k11.getShortName(), k11.getId(), k11.getUsosId())))
                .isInstanceOfSatisfying(ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));

        // Moving K11 under another faculty (WE) -> succeeds
        OrganizationalUnitDetail moved = service.updateUnit(k11.getId(), new UpdateOrganizationalUnitRequest(
                null, "Katedra Oprogramowania (przeniesiona)", "KO", we.getId(), k11.getUsosId()));
        assertThat(moved.parent().id()).isEqualTo(we.getId());
        assertThat(moved.name()).isEqualTo("Katedra Oprogramowania (przeniesiona)");
    }

    @Test
    @DisplayName("Deactivating unit with active children or current employments returns 409; empty unit can be deactivated and reactivated")
    void deactivateAndActivateRules() {
        OrganizationalUnit wi = unitByUsos("DEV-W1");
        OrganizationalUnit k12 = unitByUsos("DEV-K12");

        // Has active child departments -> 409 CONFLICT
        assertThatThrownBy(() -> service.deactivateUnit(wi.getId()))
                .isInstanceOfSatisfying(ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));

        // Has current employments -> 409 CONFLICT
        assertThatThrownBy(() -> service.deactivateUnit(k12.getId()))
                .isInstanceOfSatisfying(ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));

        // Create an empty division under K12 -> deactivate -> reactivate
        OrganizationalUnitDetail emptyDiv = service.createUnit(new CreateOrganizationalUnitRequest(
                UnitType.DIVISION, "Zakład Tymczasowy", "ZT", k12.getId(), "TEST-ZT"));
        assertThat(emptyDiv.active()).isTrue();

        OrganizationalUnitDetail deactivated = service.deactivateUnit(emptyDiv.id());
        assertThat(deactivated.active()).isFalse();

        // Already inactive -> 409
        assertThatThrownBy(() -> service.deactivateUnit(emptyDiv.id()))
                .isInstanceOfSatisfying(ApplicationException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));

        OrganizationalUnitDetail reactivated = service.activateUnit(emptyDiv.id());
        assertThat(reactivated.active()).isTrue();
    }
}
