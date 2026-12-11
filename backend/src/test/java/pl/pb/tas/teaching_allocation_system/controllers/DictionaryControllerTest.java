package pl.pb.tas.teaching_allocation_system.controllers;

import java.math.BigDecimal;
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

import pl.pb.tas.teaching_allocation_system.exceptions.GlobalExceptionHandler;
import pl.pb.tas.teaching_allocation_system.models.AcademicDegreeResponse;
import pl.pb.tas.teaching_allocation_system.models.ClassTypeResponse;
import pl.pb.tas.teaching_allocation_system.models.DutyTypeResponse;
import pl.pb.tas.teaching_allocation_system.models.PositionResponse;
import pl.pb.tas.teaching_allocation_system.models.enums.DutyCategory;
import pl.pb.tas.teaching_allocation_system.security.SecurityConfig;
import pl.pb.tas.teaching_allocation_system.services.DictionaryService;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DictionaryController.class)
@Import({ SecurityConfig.class, GlobalExceptionHandler.class })
class DictionaryControllerTest {

    private static final List<String> PATHS = List.of(
            "/api/v1/academic-degrees", "/api/v1/positions", "/api/v1/class-types", "/api/v1/duty-types");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private DictionaryService dictionaryService;

    @Test
    @DisplayName("GET /academic-degrees returns the list in the order given by the service")
    void returnsAcademicDegrees() throws Exception {
        when(dictionaryService.getAcademicDegrees()).thenReturn(List.of(
                new AcademicDegreeResponse(1L, "MGR", "magister", 10),
                new AcademicDegreeResponse(2L, "DR", "doktor", 20)));

        mockMvc.perform(get("/api/v1/academic-degrees").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].code").value("MGR"))
                .andExpect(jsonPath("$[0].name").value("magister"))
                .andExpect(jsonPath("$[0].rankOrder").value(10))
                .andExpect(jsonPath("$[1].code").value("DR"));
    }

    @Test
    @DisplayName("GET /positions returns id, code and name")
    void returnsPositions() throws Exception {
        when(dictionaryService.getPositions()).thenReturn(List.of(
                new PositionResponse(3L, "ADIUNKT", "adiunkt"),
                new PositionResponse(4L, "ASYSTENT", "asystent")));

        mockMvc.perform(get("/api/v1/positions").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(3))
                .andExpect(jsonPath("$[0].code").value("ADIUNKT"))
                .andExpect(jsonPath("$[0].name").value("adiunkt"))
                .andExpect(jsonPath("$[1].code").value("ASYSTENT"));
    }

    @Test
    @DisplayName("GET /class-types returns the hour weight")
    void returnsClassTypes() throws Exception {
        when(dictionaryService.getClassTypes()).thenReturn(List.of(
                new ClassTypeResponse(1L, "LECTURE", "wykład", new BigDecimal("1.00"))));

        mockMvc.perform(get("/api/v1/class-types").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].code").value("LECTURE"))
                .andExpect(jsonPath("$[0].name").value("wykład"))
                .andExpect(jsonPath("$[0].hourWeight").value(1.0));
    }

    @Test
    @DisplayName("GET /duty-types returns category and defaultReductionHours")
    void returnsDutyTypes() throws Exception {
        when(dictionaryService.getDutyTypes()).thenReturn(List.of(
                new DutyTypeResponse(1L, "DEAN", "dziekan", DutyCategory.ADMINISTRATIVE, new BigDecimal("120.00"))));

        mockMvc.perform(get("/api/v1/duty-types").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].code").value("DEAN"))
                .andExpect(jsonPath("$[0].category").value("ADMINISTRATIVE"))
                .andExpect(jsonPath("$[0].defaultReductionHours").value(120.0));
    }

    @Test
    @DisplayName("POST, PUT and DELETE return 405 METHOD_NOT_ALLOWED on every dictionary")
    void rejectsWritingMethods() throws Exception {
        for (String path : PATHS) {
            mockMvc.perform(post(path))
                    .andExpect(status().isMethodNotAllowed())
                    .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"))
                    .andExpect(jsonPath("$.errorId").isNotEmpty());
            mockMvc.perform(put(path))
                    .andExpect(status().isMethodNotAllowed())
                    .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
            mockMvc.perform(delete(path))
                    .andExpect(status().isMethodNotAllowed())
                    .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
        }
    }

    @Test
    @DisplayName("Database failure is mapped to 503 SERVICE_UNAVAILABLE")
    void mapsDatabaseFailureToServiceUnavailable() throws Exception {
        when(dictionaryService.getPositions()).thenThrow(new DataAccessResourceFailureException("down"));

        mockMvc.perform(get("/api/v1/positions"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
                .andExpect(jsonPath("$.errorId").isNotEmpty());
    }
}
