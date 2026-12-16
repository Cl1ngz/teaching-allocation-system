package pl.pb.tas.teaching_allocation_system.config;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import static org.assertj.core.api.Assertions.assertThat;
import com.jayway.jsonpath.JsonPath;

import pl.pb.tas.teaching_allocation_system.exceptions.FieldErrorCode;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Runs against the real application context and a PostgreSQL container, like the
// service integration tests, so no repository has to be mocked and a new
// repository does not require changes here. Skipped when Docker is unavailable.
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
class OpenApiDocsTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:15-alpine");

    @Autowired
    private MockMvc mockMvc;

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
                .andExpect(jsonPath("$.paths['/api/v1/health']").exists());
    }

        @Test
    @DisplayName("Shared error examples are registered in components (SF-60)")
    void sharedErrorExamplesAreRegistered() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components.examples.InternalError.value.code", is("INTERNAL_ERROR")))
                .andExpect(jsonPath("$.components.examples.ServiceUnavailable.value.status", is(503)))
                .andExpect(jsonPath("$.components.examples.ValidationError.value.errors[0].field", is("name")))
                .andExpect(jsonPath("$.components.schemas.ApiErrorResponse").exists());
    }

    @Test
    @DisplayName("Every operation uses the shared 500 and 503 error examples (SF-60)")
    @SuppressWarnings("unchecked")
    void everyOperationHasSharedErrors() throws Exception {
        String json = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        List<Map<String, Object>> operations = JsonPath.read(json, "$.paths.*.*");
        assertThat(operations).isNotEmpty();
        for (Map<String, Object> operation : operations) {
            String id = String.valueOf(operation.get("operationId"));
            Map<String, Object> responses = (Map<String, Object>) operation.get("responses");
            List<String> tags = (List<String>) operation.get("tags");

            assertThat(sharedExampleRef(responses, "500", "INTERNAL_ERROR"))
                    .as("500 of %s", id).isEqualTo("#/components/examples/InternalError");
            if (tags.contains("Diagnostics")) {
                assertThat(responses).as("responses of %s", id).doesNotContainKey("503");
            } else {
                assertThat(sharedExampleRef(responses, "503", "SERVICE_UNAVAILABLE"))
                        .as("503 of %s", id).isEqualTo("#/components/examples/ServiceUnavailable");
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static Object sharedExampleRef(Map<String, Object> responses, String status, String exampleKey) {
        Map<String, Object> response = (Map<String, Object>) responses.get(status);
        if (response == null) {
            return null;
        }
        Map<String, Object> content = (Map<String, Object>) response.get("content");
        Map<String, Object> problem = (Map<String, Object>) content.get("application/problem+json");
        Map<String, Object> examples = (Map<String, Object>) problem.get("examples");
        Map<String, Object> example = (Map<String, Object>) examples.get(exampleKey);
        return example == null ? null : example.get("$ref");
    }
}
