package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.AcademicYearRequest;
import pl.pb.tas.teaching_allocation_system.models.AcademicYearResponse;
import pl.pb.tas.teaching_allocation_system.models.ClassGroupListItem;
import pl.pb.tas.teaching_allocation_system.models.CourseClassHoursRequest;
import pl.pb.tas.teaching_allocation_system.models.CreateClassGroupRequest;
import pl.pb.tas.teaching_allocation_system.models.CreateCourseRequest;
import pl.pb.tas.teaching_allocation_system.models.CreateOfferingRequest;
import pl.pb.tas.teaching_allocation_system.models.GenerateClassGroupsRequest;
import pl.pb.tas.teaching_allocation_system.models.OfferingListItem;
import pl.pb.tas.teaching_allocation_system.models.SemesterRequest;
import pl.pb.tas.teaching_allocation_system.models.SemesterResponse;
import pl.pb.tas.teaching_allocation_system.models.UpdateClassGroupRequest;
import pl.pb.tas.teaching_allocation_system.models.UpdateOfferingStatusRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicDegree;
import pl.pb.tas.teaching_allocation_system.models.entities.ClassType;
import pl.pb.tas.teaching_allocation_system.models.entities.OrganizationalUnit;
import pl.pb.tas.teaching_allocation_system.models.entities.Teacher;
import pl.pb.tas.teaching_allocation_system.models.entities.TeachingAssignment;
import pl.pb.tas.teaching_allocation_system.models.enums.AssignmentStatus;
import pl.pb.tas.teaching_allocation_system.models.enums.OfferingStatus;
import pl.pb.tas.teaching_allocation_system.models.enums.Term;
import pl.pb.tas.teaching_allocation_system.models.enums.UnitType;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicDegreeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.ClassGroupRepository;
import pl.pb.tas.teaching_allocation_system.repositories.ClassTypeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.OrganizationalUnitRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeachingAssignmentRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The offering and group rules against a real PostgreSQL: the aggregation
 * queries (assignment cover), the unique constraints and the all-or-nothing
 * generation. Assignments are inserted directly through the repository: the
 * assignment endpoints belong to another feature. Requires Docker; without it
 * the class is skipped. Each test runs in a transaction that is rolled back.
 */
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class OfferingServiceIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:15-alpine");

    @Autowired private AcademicYearService academicYearService;
    @Autowired private CourseService courseService;
    @Autowired private OfferingService offeringService;
    @Autowired private ClassGroupService classGroupService;
    @Autowired private OrganizationalUnitRepository unitRepository;
    @Autowired private AcademicDegreeRepository degreeRepository;
    @Autowired private ClassTypeRepository classTypeRepository;
    @Autowired private ClassGroupRepository classGroupRepository;
    @Autowired private TeacherRepository teacherRepository;
    @Autowired private TeachingAssignmentRepository assignmentRepository;

    private long yearId;
    private long semesterId;
    private long courseId;
    private long offeringId;
    private ClassType lecture;
    private ClassType lab;
    private ClassType tutorial;
    private Teacher kowalski;
    private Teacher nowak;
    private Teacher wolinski;

    @BeforeEach
    void setUp() {
        OrganizationalUnit faculty = unitRepository
                .save(new OrganizationalUnit(UnitType.FACULTY, "Offerings Test Faculty", null));
        AcademicDegree doctor = degreeRepository.findByCode("DR").orElseThrow();
        lecture = classTypeRepository.findByCode("LECTURE").orElseThrow();
        lab = classTypeRepository.findByCode("LAB").orElseThrow();
        tutorial = classTypeRepository.findByCode("TUTORIAL").orElseThrow();
        kowalski = teacherRepository.save(new Teacher(doctor, "Jan", "Kowalski", "o-kowalski@tas.example"));
        nowak = teacherRepository.save(new Teacher(doctor, "Anna", "Nowak", "o-nowak@tas.example"));
        wolinski = teacherRepository.save(new Teacher(doctor, "Piotr", "Wolinski", "o-wolinski@tas.example"));

        AcademicYearResponse year = academicYearService.createAcademicYear(new AcademicYearRequest(
                "2026/2027", LocalDate.of(2026, 10, 1), LocalDate.of(2027, 9, 30)));
        yearId = year.id();
        SemesterResponse winter = academicYearService.addSemester(year.id(), new SemesterRequest(Term.WINTER,
                LocalDate.of(2026, 10, 1), LocalDate.of(2027, 2, 14)));
        semesterId = winter.id();

        courseId = courseService.createCourse(new CreateCourseRequest(faculty.getId(), "OFF-TEST-BD",
                "Bazy danych", null, new BigDecimal("5.0"), "OFF-TEST-C1", null,
                List.of(new CourseClassHoursRequest(lecture.getId(), new BigDecimal("15.00")),
                        new CourseClassHoursRequest(lab.getId(), new BigDecimal("30.00"))))).id();
        offeringId = offeringService.createOffering(semesterId, new CreateOfferingRequest(courseId)).id();
    }

    @Test
    @DisplayName("The assignment cover counts DRAFT and APPROVED, never CANCELLED, and fully assigned groups")
    void assignmentCoverIgnoresCancelledAssignments() {
        long l1 = classGroupService.createGroup(offeringId,
                new CreateClassGroupRequest(lab.getId(), "L1", null, null)).id();
        long l2 = classGroupService.createGroup(offeringId,
                new CreateClassGroupRequest(lab.getId(), "L2", null, null)).id();
        long lectureGroup = classGroupService.createGroup(offeringId,
                new CreateClassGroupRequest(lecture.getId(), "W1", null, null)).id();
        long l3 = classGroupService.createGroup(offeringId,
                new CreateClassGroupRequest(lab.getId(), "L3", null, null)).id();

        assign(l1, kowalski, "60.00", AssignmentStatus.DRAFT);
        assign(l1, nowak, "40.00", AssignmentStatus.APPROVED);        // 100% -> fully assigned
        assign(l2, kowalski, "40.00", AssignmentStatus.DRAFT);       // CANCELLED does not count
        assign(l2, nowak, "30.00", AssignmentStatus.CANCELLED);
        // L3 and the lecture group stay unassigned.

        OfferingListItem cover = offeringService.getOfferings(semesterId, null, null).get(0);

        assertThat(cover.groupCount()).isEqualTo(4);
        assertThat(cover.fullyAssignedGroupCount()).isEqualTo(1);
        assertThat(cover.totalHours()).isEqualByComparingTo("105.00");    // 3 x 30 + 15
        assertThat(cover.assignedHours()).isEqualByComparingTo("42.00"); // 30 + 30 x 40%

        List<ClassGroupListItem> groups = classGroupService.getGroups(offeringId);
        assertThat(groups).extracting(ClassGroupListItem::groupCode)
                .containsExactly("L1", "L2", "L3", "W1"); // LAB before LECTURE, code order
        assertThat(groups.get(0).allocationPercent()).isEqualByComparingTo("100.00");
        assertThat(groups.get(0).unallocatedHours()).isEqualByComparingTo("0.00");
        assertThat(groups.get(1).allocationPercent()).isEqualByComparingTo("40.00");
        assertThat(groups.get(1).unallocatedHours()).isEqualByComparingTo("18.00");
        assertThat(groups.get(2).allocationPercent()).isEqualByComparingTo("0.00");
        assertThat(groups.get(2).unallocatedHours()).isEqualByComparingTo("30.00");
    }

    @Test
    @DisplayName("The unit and status filters narrow the offering list")
    void offeringFilters() {
        OrganizationalUnit otherFaculty = unitRepository
                .save(new OrganizationalUnit(UnitType.FACULTY, "Other Faculty", null));
        long otherCourseId = courseService.createCourse(new CreateCourseRequest(otherFaculty.getId(),
                "OFF-TEST-ALGO", "Algorytmy", null, new BigDecimal("5.0"), "OFF-TEST-C2", null,
                List.of(new CourseClassHoursRequest(lecture.getId(), new BigDecimal("30.00"))))).id();
        long otherOfferingId = offeringService
                .createOffering(semesterId, new CreateOfferingRequest(otherCourseId)).id();
        offeringService.updateStatus(otherOfferingId, new UpdateOfferingStatusRequest(OfferingStatus.OPEN));

        assertThat(offeringService.getOfferings(semesterId, null, null)).hasSize(2);
        assertThat(offeringService.getOfferings(semesterId, otherFaculty.getId(), null))
                .extracting(OfferingListItem::courseCode).containsExactly("OFF-TEST-ALGO");
        assertThat(offeringService.getOfferings(semesterId, null, OfferingStatus.OPEN))
                .extracting(OfferingListItem::courseCode).containsExactly("OFF-TEST-ALGO");
        assertThat(offeringService.getOfferings(semesterId, otherFaculty.getId(), OfferingStatus.PLANNED))
                .isEmpty();
    }

    @Test
    @DisplayName("A course is offered once per semester, but the semester can differ")
    void duplicateOfferingInSameSemesterIsRejected() {
        assertThatThrownBy(() -> offeringService.createOffering(semesterId, new CreateOfferingRequest(courseId)))
                .isInstanceOfSatisfying(ApplicationException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));

        // The same course in another semester of the same year is fine.
        SemesterResponse summer = academicYearService.addSemester(yearId, new SemesterRequest(Term.SUMMER,
                LocalDate.of(2027, 2, 15), LocalDate.of(2027, 9, 30)));
        OfferingListItem summerOffering = offeringService
                .createOffering(summer.id(), new CreateOfferingRequest(courseId));
        assertThat(summerOffering.semesterId()).isEqualTo(summer.id());
    }

    @Test
    @DisplayName("Only the course's own class types can be offered; hours default to the planned ones")
    void classTypeMustBeOneOfTheCourses() {
        assertThatThrownBy(() -> classGroupService.createGroup(offeringId,
                new CreateClassGroupRequest(tutorial.getId(), "T1", null, null)))
                .isInstanceOfSatisfying(ApplicationException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                    assertThat(exception.getFieldErrors().get(0).code()).isEqualTo("CourseClassType");
                });

        ClassGroupListItem lectureGroup = classGroupService.createGroup(offeringId,
                new CreateClassGroupRequest(lecture.getId(), "W1", null, 150));
        assertThat(lectureGroup.hours()).isEqualByComparingTo("15.00"); // from course_class_hours
        assertThat(lectureGroup.studentCount()).isEqualTo(150);

        ClassGroupListItem shortLab = classGroupService.createGroup(offeringId,
                new CreateClassGroupRequest(lab.getId(), "L1", new BigDecimal("20.00"), null));
        assertThat(shortLab.hours()).isEqualByComparingTo("20.00"); // explicit
    }

    @Test
    @DisplayName("Generate is all-or-nothing: one existing code blocks the whole pattern")
    void generateIsAllOrNothing() {
        classGroupService.createGroup(offeringId, new CreateClassGroupRequest(lab.getId(), "L2", null, null));

        assertThatThrownBy(() -> classGroupService.generateGroups(offeringId,
                new GenerateClassGroupsRequest(lab.getId(), 4, "L", null, 20)))
                .isInstanceOfSatisfying(ApplicationException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));

        assertThat(classGroupService.getGroups(offeringId))
                .extracting(ClassGroupListItem::groupCode).containsExactly("L2"); // no L1/L3/L4
    }

    @Test
    @DisplayName("A generated pattern lands completely when no code collides")
    void generateCreatesTheFullPattern() {
        List<ClassGroupListItem> created = classGroupService.generateGroups(offeringId,
                new GenerateClassGroupsRequest(lab.getId(), 4, "L", null, 20));

        assertThat(created).extracting(ClassGroupListItem::groupCode)
                .containsExactly("L1", "L2", "L3", "L4");
        assertThat(created).extracting(ClassGroupListItem::hours)
                .allSatisfy(hours -> assertThat((BigDecimal) hours).isEqualByComparingTo("30.00"));
        // The same code is free for a different class type of the same offering.
        assertThat(classGroupService.createGroup(offeringId,
                new CreateClassGroupRequest(lecture.getId(), "L1", null, null)).groupCode()).isEqualTo("L1");
    }

    @Test
    @DisplayName("The status moves one step at a time; CLOSED blocks new groups but not edits")
    void statusTransitions() {
        long groupId = classGroupService.createGroup(offeringId,
                new CreateClassGroupRequest(lab.getId(), "L9", null, null)).id();

        offeringService.updateStatus(offeringId, new UpdateOfferingStatusRequest(OfferingStatus.OPEN));
        OfferingListItem closed = offeringService.updateStatus(offeringId,
                new UpdateOfferingStatusRequest(OfferingStatus.CLOSED));
        assertThat(closed.status()).isEqualTo(OfferingStatus.CLOSED);

        // New groups are rejected, existing ones can still be edited.
        assertThatThrownBy(() -> classGroupService.createGroup(offeringId,
                new CreateClassGroupRequest(lab.getId(), "L1", null, null)))
                .isInstanceOfSatisfying(ApplicationException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));

        ClassGroupListItem edited = classGroupService.updateGroup(groupId,
                new UpdateClassGroupRequest(0L, new BigDecimal("25.00"), 12));
        assertThat(edited.hours()).isEqualByComparingTo("25.00");
    }

    @Test
    @DisplayName("PLANNED cannot jump to CLOSED and the current status cannot be re-applied")
    void statusRejectsJumpsAndRepeats() {
        assertThatThrownBy(() -> offeringService.updateStatus(offeringId,
                new UpdateOfferingStatusRequest(OfferingStatus.CLOSED)))
                .isInstanceOfSatisfying(ApplicationException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                    assertThat(exception.getFieldErrors().get(0).code()).isEqualTo("StatusTransition");
                });
        assertThatThrownBy(() -> offeringService.updateStatus(offeringId,
                new UpdateOfferingStatusRequest(OfferingStatus.PLANNED)))
                .isInstanceOfSatisfying(ApplicationException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
    }

    @Test
    @DisplayName("A group update needs the current version and recomputes the unallocated hours")
    void groupUpdateIsVersionChecked() {
        long groupId = classGroupService.createGroup(offeringId,
                new CreateClassGroupRequest(lab.getId(), "L1", null, null)).id();
        assign(groupId, kowalski, "50.00", AssignmentStatus.DRAFT);

        assertThatThrownBy(() -> classGroupService.updateGroup(groupId,
                new UpdateClassGroupRequest(5L, new BigDecimal("60.00"), null)))
                .isInstanceOfSatisfying(ApplicationException.class,
                        exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));

        ClassGroupListItem updated = classGroupService.updateGroup(groupId,
                new UpdateClassGroupRequest(0L, new BigDecimal("60.00"), 30));
        assertThat(updated.hours()).isEqualByComparingTo("60.00");
        assertThat(updated.studentCount()).isEqualTo(30);
        assertThat(updated.allocationPercent()).isEqualByComparingTo("50.00");
        assertThat(updated.unallocatedHours()).isEqualByComparingTo("30.00"); // 60 - 60 x 50%
    }

    private void assign(long groupId, Teacher teacher, String share, AssignmentStatus status) {
        TeachingAssignment assignment = new TeachingAssignment(
                classGroupRepository.findById(groupId).orElseThrow(), teacher, new BigDecimal(share));
        assignment.setStatus(status);
        assignmentRepository.save(assignment);
    }
}
