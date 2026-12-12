package pl.pb.tas.teaching_allocation_system;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import pl.pb.tas.teaching_allocation_system.repositories.AcademicDegreeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicYearRepository;
import pl.pb.tas.teaching_allocation_system.repositories.ClassGroupRepository;
import pl.pb.tas.teaching_allocation_system.repositories.ClassTypeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.CourseClassHoursRepository;
import pl.pb.tas.teaching_allocation_system.repositories.CourseOfferingRepository;
import pl.pb.tas.teaching_allocation_system.repositories.CourseProgramRepository;
import pl.pb.tas.teaching_allocation_system.repositories.CourseRepository;
import pl.pb.tas.teaching_allocation_system.repositories.DutyTypeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.OrganizationalUnitRepository;
import pl.pb.tas.teaching_allocation_system.repositories.PositionRepository;
import pl.pb.tas.teaching_allocation_system.repositories.SemesterRepository;
import pl.pb.tas.teaching_allocation_system.repositories.SpecializationRepository;
import pl.pb.tas.teaching_allocation_system.repositories.StudyProgramRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherDutyRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherPensumRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherSpecializationRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeachingAssignmentRepository;
import pl.pb.tas.teaching_allocation_system.repositories.PensumSnapshotRepository;
import pl.pb.tas.teaching_allocation_system.repositories.WorkloadRepository;
import pl.pb.tas.teaching_allocation_system.repositories.PensumRuleRepository;
import pl.pb.tas.teaching_allocation_system.repositories.EmploymentRepository;

// The "test" profile keeps the database auto-configuration disabled, so this test
// does not require a running PostgreSQL instance. Database integration tests
// are planned in SF-12.
@SpringBootTest
@ActiveProfiles("test")
class TeachingAllocationSystemApplicationTests {

	@MockitoBean
	private TeacherRepository teacherRepository;

	@MockitoBean
	private SpecializationRepository specializationRepository;

	@MockitoBean
	private TeacherSpecializationRepository teacherSpecializationRepository;

	@Test
	void contextLoads() {
	}

	@MockitoBean
	private AcademicDegreeRepository academicDegreeRepository;

	@MockitoBean
	private PositionRepository positionRepository;

	@MockitoBean
	private ClassTypeRepository classTypeRepository;

	@MockitoBean
	private DutyTypeRepository dutyTypeRepository;

	@MockitoBean
	private AcademicYearRepository academicYearRepository;

	@MockitoBean
	private SemesterRepository semesterRepository;

	@MockitoBean
	private CourseRepository courseRepository;

	@MockitoBean
	private CourseClassHoursRepository courseClassHoursRepository;

	@MockitoBean
	private OrganizationalUnitRepository organizationalUnitRepository;

	@MockitoBean
	private ClassGroupRepository classGroupRepository;

  @MockitoBean
    private PensumRuleRepository pensumRuleRepository;

  @MockitoBean
    private EmploymentRepository employmentRepository;

	@MockitoBean
	private CourseOfferingRepository courseOfferingRepository;

	// Needed by StudyProgramService (study programs and their course plans).
	@MockitoBean
	private StudyProgramRepository studyProgramRepository;

	@MockitoBean
	private CourseProgramRepository courseProgramRepository;

	@MockitoBean
	private TeachingAssignmentRepository teachingAssignmentRepository;

	// Needed by PensumService (SF-40).
	@MockitoBean
	private TeacherDutyRepository teacherDutyRepository;

	@MockitoBean
	private TeacherPensumRepository teacherPensumRepository;

	// JDBC repository of WorkloadService (SF-44); no DataSource in the "test" profile.
	@MockitoBean
	private WorkloadRepository workloadRepository;

	// JDBC repository of PensumService (SF-61); no DataSource in the "test" profile.
	@MockitoBean
	private PensumSnapshotRepository pensumSnapshotRepository;
}
