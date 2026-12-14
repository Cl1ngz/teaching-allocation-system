package pl.pb.tas.teaching_allocation_system.config;

import java.util.Arrays;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import pl.pb.tas.teaching_allocation_system.exceptions.FieldErrorCode;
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

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The "test" profile disables the database, like in contextLoads. The
// repositories must be mocked: services (teacher, academic year, course, ...)
// need them, and without the datasource auto-configuration Spring Data
// does not create the beans.
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OpenApiDocsTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TeacherRepository teacherRepository;

    @MockitoBean
    private SpecializationRepository specializationRepository;

    @MockitoBean
    private TeacherSpecializationRepository teacherSpecializationRepository;

    @MockitoBean
    private AcademicYearRepository academicYearRepository;

    @MockitoBean
    private SemesterRepository semesterRepository;

    @MockitoBean
    private AcademicDegreeRepository academicDegreeRepository;

    @MockitoBean
    private PositionRepository positionRepository;

    @MockitoBean
    private ClassTypeRepository classTypeRepository;

    @MockitoBean
    private DutyTypeRepository dutyTypeRepository;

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

    @Test
    @DisplayName("ApiFieldError.code lists every validation code from FieldErrorCode (SF-30)")
    void fieldErrorCodesAreDocumented() throws Exception {
        String code = "$.components.schemas.ApiFieldError.properties.code";
        String[] codes = Arrays.stream(FieldErrorCode.values()).map(FieldErrorCode::code).toArray(String[]::new);
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(code + "['enum']", containsInAnyOrder(codes)))
                .andExpect(jsonPath(code + ".description", containsString("| `Exists` |")));
    }

    @Test
    @DisplayName("OpenAPI document is served as JSON and lists the existing endpoints")
    void apiDocsAreAvailable() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.info.title", is("Teaching Allocation System API")))
                .andExpect(jsonPath("$.paths['/api/v1/hello']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/health']").exists());
    }

    @Test
    @DisplayName("/health documents the HealthResponse schema (SF-33)")
    void healthUsesHealthResponseSchema() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(
                        "$.paths['/api/v1/health'].get.responses['200'].content['application/json'].schema['$ref']",
                        is("#/components/schemas/HealthResponse")))
                .andExpect(jsonPath("$.components.schemas.HealthResponse.properties.status").exists())
                .andExpect(jsonPath("$.components.schemas.HealthResponse.properties.timestamp").exists());
    }

    @Test
    @DisplayName("Workload list keeps its example and typed schema under application/json (SF-57)")
    void workloadListKeepsExampleAndSchema() throws Exception {
        String ok = "$.paths['/api/v1/academic-years/{academicYearId}/workloads'].get.responses['200']"
                + ".content['application/json']";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(ok + ".schema['$ref']",
                        is("#/components/schemas/PageResponseTeacherWorkloadListItem")))
                .andExpect(jsonPath(ok + ".example.totalElements", is(1)));
    }
}
