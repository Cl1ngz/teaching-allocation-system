package pl.pb.tas.teaching_allocation_system.controllers;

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
import pl.pb.tas.teaching_allocation_system.models.CreateOrganizationalUnitRequest;
import pl.pb.tas.teaching_allocation_system.models.OrganizationalUnitDetail;
import pl.pb.tas.teaching_allocation_system.models.OrganizationalUnitNode;
import pl.pb.tas.teaching_allocation_system.models.OrganizationalUnitParentSummary;
import pl.pb.tas.teaching_allocation_system.models.UpdateOrganizationalUnitRequest;
import pl.pb.tas.teaching_allocation_system.models.enums.UnitType;
import pl.pb.tas.teaching_allocation_system.security.SecurityConfig;
import pl.pb.tas.teaching_allocation_system.services.OrganizationalUnitService;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OrganizationalUnitController.class)
@Import({ SecurityConfig.class, GlobalExceptionHandler.class })
class OrganizationalUnitControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrganizationalUnitService unitService;

    private static OrganizationalUnitDetail sampleDetail(boolean active) {
        return new OrganizationalUnitDetail(
                3L, UnitType.DEPARTMENT, "Katedra Oprogramowania", "KO", "DEV-K11", active,
                new OrganizationalUnitParentSummary(1L, UnitType.FACULTY, "Wydział Informatyki", "WI"),
                2L);
    }

    @Test
    @DisplayName("GET /organizational-units returns tree view with nested children by default")
    void listsTree() throws Exception {
        OrganizationalUnitNode child = new OrganizationalUnitNode(
                3L, UnitType.DEPARTMENT, "Katedra Oprogramowania", "KO", "DEV-K11", true, 1L, List.of());
        OrganizationalUnitNode root = new OrganizationalUnitNode(
                1L, UnitType.FACULTY, "Wydział Informatyki", "WI", "DEV-W1", true, null, List.of(child));
        when(unitService.getUnits("tree", null, null)).thenReturn(List.of(root));

        mockMvc.perform(get("/api/v1/organizational-units"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Wydział Informatyki"))
                .andExpect(jsonPath("$[0].children[0].name").value("Katedra Oprogramowania"))
                .andExpect(jsonPath("$[0].children[0].parentId").value(1));
    }

    @Test
    @DisplayName("GET /organizational-units?view=flat omits children field and forwards filters")
    void listsFlat() throws Exception {
        OrganizationalUnitNode flat = new OrganizationalUnitNode(
                3L, UnitType.DEPARTMENT, "Katedra Oprogramowania", "KO", "DEV-K11", true, 1L, null);
        when(unitService.getUnits("flat", UnitType.DEPARTMENT, true)).thenReturn(List.of(flat));

        mockMvc.perform(get("/api/v1/organizational-units")
                        .param("view", "flat")
                        .param("type", "DEPARTMENT")
                        .param("active", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].parentId").value(1))
                .andExpect(jsonPath("$[0].children").doesNotExist());

        verify(unitService).getUnits("flat", UnitType.DEPARTMENT, true);
    }

    @Test
    @DisplayName("GET /organizational-units/{id} returns unit with parent and currentEmploymentsCount")
    void getsUnitDetail() throws Exception {
        when(unitService.getUnit(3L)).thenReturn(sampleDetail(true));

        mockMvc.perform(get("/api/v1/organizational-units/3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Katedra Oprogramowania"))
                .andExpect(jsonPath("$.parent.id").value(1))
                .andExpect(jsonPath("$.currentEmploymentsCount").value(2));
    }

    @Test
    @DisplayName("POST /organizational-units returns 201 Created with Location header")
    void createsUnit() throws Exception {
        when(unitService.createUnit(any(CreateOrganizationalUnitRequest.class))).thenReturn(sampleDetail(true));

        mockMvc.perform(post("/api/v1/organizational-units")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "unitType": "DEPARTMENT",
                                  "name": "Katedra Oprogramowania",
                                  "shortName": "KO",
                                  "parentId": 1,
                                  "usosId": "DEV-K11"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "http://localhost/api/v1/organizational-units/3"))
                .andExpect(jsonPath("$.id").value(3));
    }

    @Test
    @DisplayName("POST /organizational-units rejects blank name with 400 VALIDATION_ERROR")
    void rejectsBlankName() throws Exception {
        mockMvc.perform(post("/api/v1/organizational-units")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "unitType": "FACULTY", "name": "   " }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("name"));
        verifyNoInteractions(unitService);
    }

    @Test
    @DisplayName("POST /organizational-units maps invalid parent type to 400 VALIDATION_ERROR")
    void rejectsInvalidParentType() throws Exception {
        when(unitService.createUnit(any(CreateOrganizationalUnitRequest.class)))
                .thenThrow(ApplicationException.invalidField("parentId", "InvalidParentType",
                        "A division (DIVISION) must have a parent of type DEPARTMENT, got: FACULTY."));

        mockMvc.perform(post("/api/v1/organizational-units")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "unitType": "DIVISION", "name": "Zakład Testowy", "parentId": 1 }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("parentId"));
    }

    @Test
    @DisplayName("PUT /organizational-units/{id} maps cycle to 409 CONFLICT")
    void updateCycleConflict() throws Exception {
        when(unitService.updateUnit(eq(3L), any(UpdateOrganizationalUnitRequest.class)))
                .thenThrow(new ApplicationException(ErrorCode.CONFLICT,
                        "Moving this unit under the selected parent would create a cycle."));

        mockMvc.perform(put("/api/v1/organizational-units/3")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "name": "Katedra Oprogramowania", "parentId": 6 }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
    }

    @Test
    @DisplayName("POST /deactivate and /activate return 200 and map conflicts to 409")
    void deactivateAndActivate() throws Exception {
        when(unitService.deactivateUnit(3L)).thenReturn(sampleDetail(false));
        mockMvc.perform(post("/api/v1/organizational-units/3/deactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        when(unitService.activateUnit(3L)).thenReturn(sampleDetail(true));
        mockMvc.perform(post("/api/v1/organizational-units/3/activate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));

        when(unitService.deactivateUnit(3L))
                .thenThrow(new ApplicationException(ErrorCode.CONFLICT, "Has active children."));
        mockMvc.perform(post("/api/v1/organizational-units/3/deactivate"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
    }

    @Test
    @DisplayName("Database failure is mapped to 503 SERVICE_UNAVAILABLE")
    void databaseFailure() throws Exception {
        when(unitService.getUnits("tree", null, null))
                .thenThrow(new DataAccessResourceFailureException("down"));

        mockMvc.perform(get("/api/v1/organizational-units"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"));
    }
}
