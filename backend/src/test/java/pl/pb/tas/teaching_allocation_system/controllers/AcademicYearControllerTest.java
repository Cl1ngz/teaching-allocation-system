package pl.pb.tas.teaching_allocation_system.controllers;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.exceptions.GlobalExceptionHandler;
import pl.pb.tas.teaching_allocation_system.models.AcademicYearRequest;
import pl.pb.tas.teaching_allocation_system.models.AcademicYearResponse;
import pl.pb.tas.teaching_allocation_system.models.SemesterRequest;
import pl.pb.tas.teaching_allocation_system.models.SemesterResponse;
import pl.pb.tas.teaching_allocation_system.models.enums.Term;
import pl.pb.tas.teaching_allocation_system.security.SecurityConfig;
import pl.pb.tas.teaching_allocation_system.services.AcademicYearService;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AcademicYearController.class)
@Import({ SecurityConfig.class, GlobalExceptionHandler.class })
class AcademicYearControllerTest {

    private static final String VALID_YEAR = """
            { "label": "2026/2027", "startDate": "2026-10-01", "endDate": "2027-09-30" }
            """;
    private static final String VALID_SEMESTER = """
            { "term": "WINTER", "startDate": "2026-10-01", "endDate": "2027-02-14" }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AcademicYearService academicYearService;

    private static AcademicYearResponse sampleYear() {
        return new AcademicYearResponse(1L, "2026/2027",
                LocalDate.of(2026, 10, 1), LocalDate.of(2027, 9, 30),
                List.of(new SemesterResponse(1L, Term.WINTER,
                        LocalDate.of(2026, 10, 1), LocalDate.of(2027, 2, 14))));
    }

    @Test
    @DisplayName("GET /academic-years returns years with their semesters")
    void listsAcademicYears() throws Exception {
        when(academicYearService.getAcademicYears()).thenReturn(List.of(sampleYear()));

        mockMvc.perform(get("/api/v1/academic-years").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].label").value("2026/2027"))
                .andExpect(jsonPath("$[0].startDate").value("2026-10-01"))
                .andExpect(jsonPath("$[0].semesters[0].term").value("WINTER"))
                .andExpect(jsonPath("$[0].semesters[0].endDate").value("2027-02-14"));
    }

    @Test
    @DisplayName("GET /academic-years/current returns the current year")
    void returnsCurrentAcademicYear() throws Exception {
        when(academicYearService.getCurrentAcademicYear()).thenReturn(sampleYear());

        mockMvc.perform(get("/api/v1/academic-years/current"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.label").value("2026/2027"));
    }

    @Test
    @DisplayName("GET /academic-years/current returns 404 NOT_FOUND when no year contains today")
    void currentNotFound() throws Exception {
        when(academicYearService.getCurrentAcademicYear())
                .thenThrow(new ApplicationException(ErrorCode.NOT_FOUND, "No academic year contains today's date."));

        mockMvc.perform(get("/api/v1/academic-years/current"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"))
                .andExpect(jsonPath("$.instance").value("/api/v1/academic-years/current"))
                .andExpect(jsonPath("$.errorId").isNotEmpty());
    }

    @Test
    @DisplayName("POST /academic-years creates a year and returns 201")
    void createsAcademicYear() throws Exception {
        when(academicYearService.createAcademicYear(any(AcademicYearRequest.class)))
                .thenReturn(new AcademicYearResponse(1L, "2026/2027",
                        LocalDate.of(2026, 10, 1), LocalDate.of(2027, 9, 30), List.of()));

        mockMvc.perform(post("/api/v1/academic-years")
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_YEAR))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.label").value("2026/2027"))
                .andExpect(jsonPath("$.semesters").isEmpty());
    }

    @Test
    @DisplayName("Label 2026/2028 is rejected with 400 and points to the label field")
    void rejectsNonConsecutiveYears() throws Exception {
        mockMvc.perform(post("/api/v1/academic-years")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "label": "2026/2028", "startDate": "2026-10-01", "endDate": "2027-09-30" }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("label"))
                .andExpect(jsonPath("$.errors[0].code").value("ConsecutiveYears"));
        verifyNoInteractions(academicYearService);
    }

    @Test
    @DisplayName("Wrong label format and a missing label are rejected")
    void rejectsBadLabel() throws Exception {
        mockMvc.perform(post("/api/v1/academic-years")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "label": "2026-2027", "startDate": "2026-10-01", "endDate": "2027-09-30" }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("label"))
                .andExpect(jsonPath("$.errors[0].code").value("Pattern"));

        mockMvc.perform(post("/api/v1/academic-years")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "startDate": "2026-10-01", "endDate": "2027-09-30" }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("label"))
                .andExpect(jsonPath("$.errors[0].code").value("NotNull"));
    }

    @Test
    @DisplayName("End date not after the start date is rejected on the endDate field")
    void rejectsEndBeforeStart() throws Exception {
        mockMvc.perform(post("/api/v1/academic-years")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "label": "2026/2027", "startDate": "2027-09-30", "endDate": "2026-10-01" }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("endDate"))
                .andExpect(jsonPath("$.errors[0].code").value("EndAfterStart"));
    }

    @Test
    @DisplayName("An unreadable date returns MALFORMED_REQUEST")
    void rejectsMalformedDate() throws Exception {
        mockMvc.perform(post("/api/v1/academic-years")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "label": "2026/2027", "startDate": "not-a-date", "endDate": "2027-09-30" }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    @DisplayName("Overlapping academic year or duplicate label returns 409 CONFLICT")
    void yearConflict() throws Exception {
        when(academicYearService.createAcademicYear(any(AcademicYearRequest.class)))
                .thenThrow(new ApplicationException(ErrorCode.CONFLICT,
                        "The academic year overlaps an existing academic year."));

        mockMvc.perform(post("/api/v1/academic-years")
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_YEAR))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.detail").value("The academic year overlaps an existing academic year."));
    }

    @Test
    @DisplayName("POST /academic-years/{id}/semesters creates a semester and returns 201")
    void addsSemester() throws Exception {
        when(academicYearService.addSemester(eq(1L), any(SemesterRequest.class)))
                .thenReturn(new SemesterResponse(5L, Term.WINTER,
                        LocalDate.of(2026, 10, 1), LocalDate.of(2027, 2, 14)));

        mockMvc.perform(post("/api/v1/academic-years/1/semesters")
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_SEMESTER))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.term").value("WINTER"));
        verify(academicYearService).addSemester(eq(1L), any(SemesterRequest.class));
    }

    @Test
    @DisplayName("Semester outside the year returns 400 VALIDATION_ERROR")
    void semesterOutsideYear() throws Exception {
        when(academicYearService.addSemester(eq(1L), any(SemesterRequest.class)))
                .thenThrow(new ApplicationException(ErrorCode.VALIDATION_ERROR,
                        "The semester must lie within the academic year."));

        mockMvc.perform(post("/api/v1/academic-years/1/semesters")
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_SEMESTER))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    @DisplayName("Second semester of the same term returns 409 CONFLICT")
    void duplicateTerm() throws Exception {
        when(academicYearService.addSemester(eq(1L), any(SemesterRequest.class)))
                .thenThrow(new ApplicationException(ErrorCode.CONFLICT,
                        "The academic year already has a semester of this term."));

        mockMvc.perform(post("/api/v1/academic-years/1/semesters")
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_SEMESTER))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
    }

    @Test
    @DisplayName("Semester of an unknown year returns 404; an unknown term returns 400; invalid dates return 400")
    void semesterErrors() throws Exception {
        when(academicYearService.addSemester(eq(99L), any(SemesterRequest.class)))
                .thenThrow(new ApplicationException(ErrorCode.NOT_FOUND, "Academic year not found."));

        mockMvc.perform(post("/api/v1/academic-years/99/semesters")
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_SEMESTER))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        mockMvc.perform(post("/api/v1/academic-years/1/semesters")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "term": "AUTUMN", "startDate": "2026-10-01", "endDate": "2027-02-14" }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));

        mockMvc.perform(post("/api/v1/academic-years/1/semesters")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "term": "WINTER", "startDate": "2027-02-14", "endDate": "2026-10-01" }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("endDate"));
    }

    @Test
    @DisplayName("Database failure is mapped to 503 SERVICE_UNAVAILABLE")
    void databaseFailure() throws Exception {
        when(academicYearService.getAcademicYears()).thenThrow(new DataAccessResourceFailureException("down"));

        mockMvc.perform(get("/api/v1/academic-years"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"));
    }
}
