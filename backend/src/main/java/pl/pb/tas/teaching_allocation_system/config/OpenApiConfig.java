package pl.pb.tas.teaching_allocation_system.config;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.examples.Example;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;

@Configuration
public class OpenApiConfig {

    /** Names of the shared error examples registered in components.examples (SF-60). */
    public static final String EXAMPLE_VALIDATION_ERROR = "ValidationError";
    public static final String EXAMPLE_MALFORMED_REQUEST = "MalformedRequest";
    public static final String EXAMPLE_NOT_FOUND = "NotFound";
    public static final String EXAMPLE_METHOD_NOT_ALLOWED = "MethodNotAllowed";
    public static final String EXAMPLE_CONFLICT = "Conflict";
    public static final String EXAMPLE_SERVICE_UNAVAILABLE = "ServiceUnavailable";
    public static final String EXAMPLE_INTERNAL_ERROR = "InternalError";

    /** Prefix of a reference to a shared example, e.g. for @ExampleObject(ref = ...). */
    public static final String EXAMPLE_REF_PREFIX = "#/components/examples/";

    @Bean
    OpenAPI teachingAllocationOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Teaching Allocation System API")
                        .version("v1")
                        .description("REST API for managing academic teaching workloads."))
                .components(new Components()
                        .addExamples(EXAMPLE_VALIDATION_ERROR, errorExample(
                                ErrorCode.VALIDATION_ERROR, "Invalid request body or parameter",
                                List.of(fieldError("name", "NotBlank", "must not be blank"))))
                        .addExamples(EXAMPLE_MALFORMED_REQUEST, errorExample(
                                ErrorCode.MALFORMED_REQUEST, "Malformed or unreadable request", null))
                        .addExamples(EXAMPLE_NOT_FOUND, errorExample(
                                ErrorCode.NOT_FOUND, "Resource not found", null))
                        .addExamples(EXAMPLE_METHOD_NOT_ALLOWED, errorExample(
                                ErrorCode.METHOD_NOT_ALLOWED, "HTTP method not allowed", null))
                        .addExamples(EXAMPLE_CONFLICT, errorExample(
                                ErrorCode.CONFLICT, "Conflict with the current state", null))
                        .addExamples(EXAMPLE_SERVICE_UNAVAILABLE, errorExample(
                                ErrorCode.SERVICE_UNAVAILABLE, "Database unavailable", null))
                        .addExamples(EXAMPLE_INTERNAL_ERROR, errorExample(
                                ErrorCode.INTERNAL_ERROR, "Unexpected server error", null)));
    }

    /**
     * Builds an RFC 9457 error example from the {@link ErrorCode}, so the title, status
     * and detail always match what GlobalExceptionHandler returns for that code.
     */
    private static Example errorExample(ErrorCode code, String summary, List<Map<String, Object>> errors) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", "about:blank");
        body.put("title", code.getStatus().getReasonPhrase());
        body.put("status", code.getStatus().value());
        body.put("detail", code.getDefaultMessage());
        body.put("instance", "/api/v1/resource");
        body.put("code", code.name());
        body.put("timestamp", "2026-12-07T10:00:00Z");
        body.put("errorId", "550e8400-e29b-41d4-a716-446655440000");
        if (errors != null) {
            body.put("errors", errors);
        }
        return new Example().summary(summary).value(body);
    }

    private static Map<String, Object> fieldError(String field, String code, String message) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("field", field);
        error.put("code", code);
        error.put("message", message);
        return error;
    }
}
