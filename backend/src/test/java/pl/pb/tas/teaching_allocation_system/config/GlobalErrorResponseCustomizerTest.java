package pl.pb.tas.teaching_allocation_system.config;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalErrorResponseCustomizerTest {

    private final GlobalErrorResponseCustomizer customizer = new GlobalErrorResponseCustomizer();

    @Test
    @DisplayName("Adds 500 and 503 with the shared schema and examples to an operation that has none")
    void addsSharedErrors() {
        Operation operation = new Operation().tags(List.of("Teachers"));

        customizer.customize(operation, null);

        assertThat(operation.getResponses()).containsKeys("500", "503");

        MediaType internal = operation.getResponses().get("500").getContent().get("application/problem+json");
        assertThat(internal.getSchema().get$ref()).isEqualTo("#/components/schemas/ApiErrorResponse");
        assertThat(internal.getExamples().get("INTERNAL_ERROR").get$ref())
                .isEqualTo("#/components/examples/InternalError");
        assertThat(operation.getResponses().get("500").getDescription())
                .isEqualTo("Unexpected server error (INTERNAL_ERROR)");

        MediaType unavailable = operation.getResponses().get("503").getContent().get("application/problem+json");
        assertThat(unavailable.getSchema().get$ref()).isEqualTo("#/components/schemas/ApiErrorResponse");
        assertThat(unavailable.getExamples().get("SERVICE_UNAVAILABLE").get$ref())
                .isEqualTo("#/components/examples/ServiceUnavailable");
    }

    @Test
    @DisplayName("Skips 503 for Diagnostics operations (they do not use the database) but keeps 500")
    void skipsServiceUnavailableForDiagnostics() {
        Operation operation = new Operation().tags(List.of("Diagnostics"));

        customizer.customize(operation, null);

        assertThat(operation.getResponses()).containsKey("500").doesNotContainKey("503");
    }

    @Test
    @DisplayName("Does not replace responses declared on the operation")
    void keepsDeclaredResponses() {
        ApiResponses declared = new ApiResponses();
        declared.addApiResponse("200", new ApiResponse().description("OK"));
        declared.addApiResponse("503", new ApiResponse().description("custom 503"));
        Operation operation = new Operation().tags(List.of("Teachers")).responses(declared);

        customizer.customize(operation, null);

        assertThat(operation.getResponses().get("503").getDescription()).isEqualTo("custom 503");
        assertThat(operation.getResponses().get("200").getDescription()).isEqualTo("OK");
        assertThat(operation.getResponses()).containsKey("500");
    }

    @Test
    @DisplayName("Works for an operation without any responses object")
    void handlesMissingResponses() {
        Operation operation = new Operation();

        customizer.customize(operation, null);

        assertThat(operation.getResponses()).containsKeys("500", "503");
    }
}
