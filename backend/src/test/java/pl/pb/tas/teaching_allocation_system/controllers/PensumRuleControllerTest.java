package pl.pb.tas.teaching_allocation_system.controllers;

import java.math.BigDecimal;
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
import pl.pb.tas.teaching_allocation_system.models.ClosePensumRuleRequest;
import pl.pb.tas.teaching_allocation_system.models.CreatePensumRuleRequest;
import pl.pb.tas.teaching_allocation_system.models.PensumRuleResponse;
import pl.pb.tas.teaching_allocation_system.models.enums.EmployeeGroup;
import pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType;
import pl.pb.tas.teaching_allocation_system.security.SecurityConfig;
import pl.pb.tas.teaching_allocation_system.services.PensumRuleService;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PensumRuleController.class)
@Import({ SecurityConfig.class, GlobalExceptionHandler.class })
class PensumRuleControllerTest {

    private static final String VALID_CREATE = """
            {
              "positionId": 3,
              "employeeGroup": "RESEARCH_TEACHING",
              "employmentType": "PRIMARY",
              "annualHours": 240.00,
              "validFrom": "2026-10-01"
            }
            """;

    private static final String VALID_CLOSE = """
            { "validTo": "2026-09-30" }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PensumRuleService pensumRuleService;

    private static PensumRuleResponse sampleRule(LocalDate validTo) {
        return new PensumRuleResponse(1L, 3L, "ADIUNKT", "adiunkt",
                EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY,
                new BigDecimal("240.00"), LocalDate.of(2024, 10, 1), validTo);
    }

    @Test
    @DisplayName("GET /pensum-rules forwards filters and returns rules")
    void listsRulesWithFilters() throws Exception {
        LocalDate date = LocalDate.of(2026, 12, 6);
        when(pensumRuleService.getRules(date, 3L, EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY))
                .thenReturn(List.of(sampleRule(null)));

        mockMvc.perform(get("/api/v1/pensum-rules")
                        .param("validOn", "2026-12-06")
                        .param("positionId", "3")
                        .param("employeeGroup", "RESEARCH_TEACHING")
                        .param("employmentType", "PRIMARY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].positionCode").value("ADIUNKT"))
                .andExpect(jsonPath("$[0].annualHours").value(240.00))
                .andExpect(jsonPath("$[0].validFrom").value("2024-10-01"));

        verify(pensumRuleService).getRules(date, 3L, EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY);
    }

    @Test
    @DisplayName("GET /pensum-rules rejects malformed date or enum with 400 MALFORMED_REQUEST")
    void rejectsBadQueryParams() throws Exception {
        mockMvc.perform(get("/api/v1/pensum-rules").param("validOn", "not-a-date"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));

        mockMvc.perform(get("/api/v1/pensum-rules").param("employeeGroup", "UNKNOWN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));

        verifyNoInteractions(pensumRuleService);
    }

    @Test
    @DisplayName("POST /pensum-rules creates a rule and returns 201")
    void createsRule() throws Exception {
        when(pensumRuleService.createRule(any(CreatePensumRuleRequest.class)))
                .thenReturn(sampleRule(null));

        mockMvc.perform(post("/api/v1/pensum-rules")
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_CREATE))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.positionCode").value("ADIUNKT"));
    }

    @Test
    @DisplayName("POST /pensum-rules rejects negative annualHours with 400 VALIDATION_ERROR")
    void rejectsNegativeAnnualHours() throws Exception {
        mockMvc.perform(post("/api/v1/pensum-rules")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "positionId": 3,
                                  "employeeGroup": "RESEARCH_TEACHING",
                                  "employmentType": "PRIMARY",
                                  "annualHours": -10,
                                  "validFrom": "2026-10-01"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("annualHours"));
        verifyNoInteractions(pensumRuleService);
    }

    @Test
    @DisplayName("POST /pensum-rules maps overlap to 409 CONFLICT and unknown position to 400 VALIDATION_ERROR")
    void createErrors() throws Exception {
        when(pensumRuleService.createRule(any(CreatePensumRuleRequest.class)))
                .thenThrow(new ApplicationException(ErrorCode.CONFLICT, "Overlapping rule."));

        mockMvc.perform(post("/api/v1/pensum-rules")
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_CREATE))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));

        when(pensumRuleService.createRule(any(CreatePensumRuleRequest.class)))
                .thenThrow(ApplicationException.invalidField("positionId", "Exists", "position does not exist"));

        mockMvc.perform(post("/api/v1/pensum-rules")
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_CREATE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("positionId"))
                .andExpect(jsonPath("$.errors[0].code").value("Exists"));
    }

    @Test
    @DisplayName("POST /pensum-rules/{id}/close closes a rule and returns 200")
    void closesRule() throws Exception {
        when(pensumRuleService.closeRule(eq(1L), any(ClosePensumRuleRequest.class)))
                .thenReturn(sampleRule(LocalDate.of(2026, 9, 30)));

        mockMvc.perform(post("/api/v1/pensum-rules/1/close")
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_CLOSE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.validTo").value("2026-09-30"));
    }

    @Test
    @DisplayName("POST /pensum-rules/{id}/close validates request and maps service errors")
    void closeErrors() throws Exception {
        mockMvc.perform(post("/api/v1/pensum-rules/1/close")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("validTo"));

        when(pensumRuleService.closeRule(eq(999L), any(ClosePensumRuleRequest.class)))
                .thenThrow(new ApplicationException(ErrorCode.NOT_FOUND, "Pensum rule not found."));

        mockMvc.perform(post("/api/v1/pensum-rules/999/close")
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_CLOSE))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));

        when(pensumRuleService.closeRule(eq(1L), any(ClosePensumRuleRequest.class)))
                .thenThrow(new ApplicationException(ErrorCode.CONFLICT, "Already closed."));

        mockMvc.perform(post("/api/v1/pensum-rules/1/close")
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_CLOSE))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
    }

    @Test
    @DisplayName("Database failure is mapped to 503 SERVICE_UNAVAILABLE")
    void databaseFailure() throws Exception {
        when(pensumRuleService.getRules(null, null, null, null))
                .thenThrow(new DataAccessResourceFailureException("down"));

        mockMvc.perform(get("/api/v1/pensum-rules"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"));
    }
}
