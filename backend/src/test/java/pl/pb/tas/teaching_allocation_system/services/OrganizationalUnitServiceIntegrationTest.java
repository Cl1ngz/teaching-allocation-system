package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.PersistenceContext;

import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import pl.pb.tas.teaching_allocation_system.IntegrationTestBase;
import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.CreateOrganizationalUnitRequest;
import pl.pb.tas.teaching_allocation_system.models.OrganizationalUnitDetail;
import pl.pb.tas.teaching_allocation_system.models.OrganizationalUnitNode;
import pl.pb.tas.teaching_allocation_system.models.UpdateOrganizationalUnitRequest;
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
import static pl.pb.tas.teaching_allocation_system.TestHelper.statistics;

/**
 * Verifies organizational unit hierarchy rules, single-query tree loading,
 * cycle detection, deactivation guards and dev sample data against real PostgreSQL.
 * Requires Docker; without it the class is skipped. Each test is rolled back.
 */
class OrganizationalUnitServiceIntegrationTest extends IntegrationTestBase {

    @Autowired
    private OrganizationalUnitService service;

    @Autowired
    private OrganizationalUnitRepository unitRepository;

    @Autowired
    private AcademicDegreeRepository degreeRepository;

    @Autowired
    private PositionRepository positionRepository;

    @Autowired
    private TeacherRepository teacherRepository;

    @Autowired
    private EmploymentRepository employmentRepository;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @PersistenceContext
    private EntityManager entityManager;

    @BeforeEach
    void setUp() {
        OrganizationalUnit wi = saveUnit(UnitType.FACULTY, "Wydział Informatyki", "WI", "DEV-W1", null);
        OrganizationalUnit we = saveUnit(UnitType.FACULTY, "Wydział Elektryczny", "WE", "DEV-W2", null);
        OrganizationalUnit k11 = saveUnit(UnitType.DEPARTMENT, "Katedra Oprogramowania", "KO", "DEV-K11", wi);
        OrganizationalUnit k12 = saveUnit(UnitType.DEPARTMENT, "Katedra Systemów Informatycznych", "KSI", "DEV-K12", wi);
        saveUnit(UnitType.DEPARTMENT, "Katedra Automatyki", "KA", "DEV-K21", we);
        saveUnit(UnitType.DIVISION, "Zakład Inżynierii Oprogramowania", "ZIO", "DEV-Z111", k11);
        saveUnit(UnitType.DIVISION, "Zakład Baz Danych", "ZBD", "DEV-Z112", k11);

        AcademicDegree mgr = degreeRepository.findByCode("MGR").orElseThrow();
        Position adiunkt = positionRepository.findByCode("ADIUNKT").orElseThrow();
        Position asystent = positionRepository.findByCode("ASYSTENT").orElseThrow();

        Teacher t1 = teacherRepository.save(new Teacher(mgr, "Tomasz", "Roboczy", "t.roboczy@tas.example"));
        Teacher t2 = teacherRepository.save(new Teacher(mgr, "Piotr", "Testowy", "p.testowy@tas.example"));
        Teacher t3 = teacherRepository.save(new Teacher(mgr, "Anna", "Nowak", "a.nowak@tas.example"));
        Teacher t4 = teacherRepository.save(new Teacher(mgr, "Krzysztof", "Zastępczy", "k.zastepczy@tas.example"));

        employmentRepository.save(new Employment(t1, k12, asystent, EmployeeGroup.RESEARCH_TEACHING,
                EmploymentType.PRIMARY, new BigDecimal("1.00"), LocalDate.of(2023, 10, 1), null));
        employmentRepository.save(new Employment(t2, k12, adiunkt, EmployeeGroup.TEACHING,
                EmploymentType.PRIMARY, new BigDecimal("1.00"), LocalDate.of(2020, 10, 1), null));
        employmentRepository.save(new Employment(t3, k12, asystent, EmployeeGroup.RESEARCH_TEACHING,
                EmploymentType.PRIMARY, new BigDecimal("1.00"), LocalDate.of(2016, 10, 1), LocalDate.of(2020, 9, 30)));
        employmentRepository.save(new Employment(t3, k12, adiunkt, EmployeeGroup.RESEARCH_TEACHING,
                EmploymentType.PRIMARY, new BigDecimal("1.00"), LocalDate.of(2020, 10, 1), null));
        employmentRepository.save(new Employment(t4, k12, asystent, EmployeeGroup.RESEARCH_TEACHING,
                EmploymentType.PRIMARY, new BigDecimal("1.00"), LocalDate.of(2021, 10, 1), LocalDate.of(2025, 9, 30)));
    }

    private OrganizationalUnit saveUnit(UnitType type, String name, String shortName,
            String usosId, OrganizationalUnit parent) {
        OrganizationalUnit unit = new OrganizationalUnit(type, name, parent);
        unit.setShortName(shortName);
        unit.setUsosId(usosId);
        return unitRepository.save(unit);
    }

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
