package pl.pb.tas.teaching_allocation_system.config;

import java.util.Arrays;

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
                .andExpect(jsonPath("$.paths['/api/v1/hello']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/health']").exists());
    }
}
