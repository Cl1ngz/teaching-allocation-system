package pl.pb.tas.teaching_allocation_system.repositories;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.hibernate.Hibernate;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.PersistenceContext;
import pl.pb.tas.teaching_allocation_system.models.CourseListItem;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicYear;
import pl.pb.tas.teaching_allocation_system.models.entities.ClassGroup;
import pl.pb.tas.teaching_allocation_system.models.entities.ClassType;
import pl.pb.tas.teaching_allocation_system.models.entities.Course;
import pl.pb.tas.teaching_allocation_system.models.entities.CourseClassHours;
import pl.pb.tas.teaching_allocation_system.models.entities.CourseOffering;
import pl.pb.tas.teaching_allocation_system.models.entities.OrganizationalUnit;
import pl.pb.tas.teaching_allocation_system.models.entities.Semester;
import pl.pb.tas.teaching_allocation_system.models.entities.StudyProgram;
import pl.pb.tas.teaching_allocation_system.models.entities.CourseProgram;
import pl.pb.tas.teaching_allocation_system.models.enums.StudyLevel;
import pl.pb.tas.teaching_allocation_system.models.enums.Term;
import pl.pb.tas.teaching_allocation_system.models.enums.UnitType;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Course list and class-hours queries on a real PostgreSQL started by
 * Testcontainers. The full application context runs the Flyway migrations and
 * Hibernate validates the entities against them. Requires Docker; without it
 * the class is skipped. Each test runs in a transaction that is rolled back.
 */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class CourseRepositoryTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:15-alpine");

    @Autowired
    private CourseRepository courseRepository;

    @Autowired
    private CourseClassHoursRepository classHoursRepository;

    @Autowired
    private OrganizationalUnitRepository unitRepository;

    @Autowired
    private ClassTypeRepository classTypeRepository;

    @Autowired
    private AcademicYearRepository academicYearRepository;

    @Autowired
    private SemesterRepository semesterRepository;

    @Autowired
    private CourseOfferingRepository courseOfferingRepository;

    @Autowired
    private ClassGroupRepository classGroupRepository;

    @Autowired
    private StudyProgramRepository programRepository;

    @Autowired
    private CourseProgramRepository courseProgramRepository;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @PersistenceContext
    private EntityManager entityManager;

    private OrganizationalUnit unitA;
    private OrganizationalUnit unitB;
    private Course algorithms;
    private Course databases;
    private Course electronics;

    @BeforeEach
    void setUp() {
        OrganizationalUnit faculty = unitRepository.save(
                new OrganizationalUnit(UnitType.FACULTY, "Wydział Informatyki", null));
        unitA = unitRepository.save(
                new OrganizationalUnit(UnitType.DEPARTMENT, "Katedra Oprogramowania", faculty));
        unitB = unitRepository.save(
                new OrganizationalUnit(UnitType.DEPARTMENT, "Katedra Elektroniki", faculty));

        algorithms = courseRepository.save(course(unitA, "INF-ALG", "Algorytmy i struktury danych",
                "Algorithms and Data Structures", "5.0", true));
        databases = courseRepository.save(course(unitA, "INF-DB", "Bazy danych", "Databases", "6.0", false));
        electronics = courseRepository.save(course(unitB, "ELE-1", "Elektronika", null, "4.0", true));

        classHoursRepository.save(new CourseClassHours(algorithms,
                classTypeRepository.findByCode("LECTURE").orElseThrow(), new BigDecimal("30.00")));
        classHoursRepository.save(new CourseClassHours(algorithms,
                classTypeRepository.findByCode("LAB").orElseThrow(), new BigDecimal("15.00")));

        entityManager.flush();
        entityManager.clear();
        statistics().clear();
    }

    @Test
    @DisplayName("List: all filters combined")
    void listCombinesUnitActiveAndSearchFilters() {
        Page<CourseListItem> page = courseRepository.findListItems(
                unitA.getId(), null, true, "%alg%", PageRequest.of(0, 20));

        assertThat(page.getContent()).extracting(CourseListItem::code).containsExactly("INF-ALG");
    }

    @Test
    @DisplayName("List: unit filter only")
    void listFiltersByUnit() {
        List<String> codes = courseRepository.findListItems(unitB.getId(), null, null, null, PageRequest.of(0, 20))
                .getContent().stream().map(CourseListItem::code).toList();

        assertThat(codes).containsExactly("ELE-1");
    }

    @Test
    @DisplayName("List: active filter only")
    void listFiltersByActiveFlag() {
        List<String> codes = courseRepository.findListItems(null, null, false, null, PageRequest.of(0, 20))
                .getContent().stream().map(CourseListItem::code).toList();

        assertThat(codes).containsExactly("INF-DB");
    }

    @Test
    @DisplayName("List: study program filter keeps courses planned in the program")
    void listFiltersByStudyProgram() {
        StudyProgram program = programRepository.save(new StudyProgram(
                unitA, "TEST-INF", "Informatyka", StudyLevel.BACHELOR));
        courseProgramRepository.save(new CourseProgram(algorithms, program, (short) 1, true));
        courseProgramRepository.save(new CourseProgram(electronics, program, (short) 3, false));
        entityManager.flush();
        entityManager.clear();

        List<String> inProgram = courseRepository.findListItems(
                        null, program.getId(), null, null, PageRequest.of(0, 20))
                .getContent().stream().map(CourseListItem::code).toList();
        assertThat(inProgram).containsExactlyInAnyOrder("INF-ALG", "ELE-1");

        List<String> outside = courseRepository.findListItems(
                        null, program.getId() + 1000, null, null, PageRequest.of(0, 20))
                .getContent().stream().map(CourseListItem::code).toList();
        assertThat(outside).isEmpty();
    }

    @Test
    @DisplayName("List: q matches code, Polish name and English name")
    void searchMatchesCodeAndBothNames() {
        assertThat(codes(null, null, "%inf-alg%")).containsExactly("INF-ALG");
        assertThat(codes(null, null, "%bazy%")).containsExactly("INF-DB");
        assertThat(codes(null, null, "%data struct%")).containsExactly("INF-ALG");
    }

    @Test
    @DisplayName("List: null filters disable all conditions")
    void nullFiltersReturnAllCourses() {
        assertThat(codes(null, null, null)).containsExactlyInAnyOrder("INF-ALG", "INF-DB", "ELE-1");
    }

    @Test
    @DisplayName("List: pagination totals come from the database")
    void listPaginatesInTheDatabase() {
        Page<CourseListItem> firstPage = courseRepository.findListItems(null, null, null, null, PageRequest.of(0, 2));
        Page<CourseListItem> secondPage = courseRepository.findListItems(null, null, null, null, PageRequest.of(1, 2));

        assertThat(firstPage.getContent()).hasSize(2);
        assertThat(firstPage.getTotalElements()).isEqualTo(3);
        assertThat(firstPage.getTotalPages()).isEqualTo(2);
        assertThat(secondPage.getNumber()).isEqualTo(1);
    }

    @Test
    @DisplayName("List: sorting is applied in SQL (name desc, code asc)")
    void listSortsInTheDatabase() {
        Page<CourseListItem> byNameDesc = courseRepository.findListItems(null, null, null, null,
                PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "c.name")));
        assertThat(byNameDesc.getContent()).extracting(CourseListItem::code)
                .containsExactly("ELE-1", "INF-DB", "INF-ALG");

        Page<CourseListItem> byCodeAsc = courseRepository.findListItems(null, null, null, null,
                PageRequest.of(0, 20, Sort.by(Sort.Order.asc("c.code"))));
        assertThat(byCodeAsc.getContent()).extracting(CourseListItem::code)
                .containsExactly("ELE-1", "INF-ALG", "INF-DB");
    }

    @Test
    @DisplayName("Class hours come with the class type in one query")
    void classHoursAreLoadedWithClassTypeInOneQuery() {
        List<CourseClassHours> hours = classHoursRepository.findWithClassTypeByCourseId(algorithms.getId());

        assertThat(hours).hasSize(2);
        assertThat(hours).allSatisfy(
                row -> assertThat(Hibernate.isInitialized(row.getClassType())).isTrue());
        assertThat(hours).extracting(row -> row.getClassType().getCode())
                .containsExactlyInAnyOrder("LECTURE", "LAB");
        assertThat(statistics().getPrepareStatementCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Class types used by groups of the course's offerings block their removal")
    void classTypesUsedByGroupsOfTheCourse() {
        ClassType lecture = classTypeRepository.findByCode("LECTURE").orElseThrow();
        ClassType lab = classTypeRepository.findByCode("LAB").orElseThrow();

        Semester semester = semesterRepository.save(new Semester(
                academicYearRepository.save(new AcademicYear("2026/2027",
                        LocalDate.of(2026, 10, 1), LocalDate.of(2027, 9, 30))),
                Term.WINTER, LocalDate.of(2026, 10, 1), LocalDate.of(2027, 2, 28)));
        CourseOffering offering = courseOfferingRepository.save(new CourseOffering(algorithms, semester));
        classGroupRepository.save(new ClassGroup(offering, lecture, "C1", new BigDecimal("30.00")));
        classGroupRepository.save(new ClassGroup(offering, lab, "L1", new BigDecimal("15.00")));
        entityManager.flush();
        entityManager.clear();

        assertThat(classGroupRepository.findUsedClassTypeIds(algorithms.getId(),
                Set.of(lecture.getId(), lab.getId())))
                .containsExactlyInAnyOrder(lecture.getId(), lab.getId());
        // Not offered: nothing blocks anything.
        assertThat(classGroupRepository.findUsedClassTypeIds(databases.getId(),
                Set.of(lecture.getId(), lab.getId()))).isEmpty();
        // Type not used by any group.
        assertThat(classGroupRepository.findUsedClassTypeIds(algorithms.getId(),
                Set.of(999999L))).isEmpty();
    }

    @Test
    @DisplayName("Bulk delete removes all hours rows of a course")
    void deleteByCourseIdRemovesAllRows() {
        classHoursRepository.deleteByCourseId(algorithms.getId());

        assertThat(classHoursRepository.findByCourseId(algorithms.getId())).isEmpty();
    }

    private List<String> codes(Long unitId, Boolean active, String q) {
        return courseRepository.findListItems(unitId, null, active, q, PageRequest.of(0, 20))
                .getContent().stream().map(CourseListItem::code).toList();
    }

    private static Course course(OrganizationalUnit unit, String code, String name, String nameEn,
            String ects, boolean active) {
        Course course = new Course(unit, code, name, new BigDecimal(ects));
        course.setNameEn(nameEn);
        course.setActive(active);
        return course;
    }

    private Statistics statistics() {
        return entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    }
}
