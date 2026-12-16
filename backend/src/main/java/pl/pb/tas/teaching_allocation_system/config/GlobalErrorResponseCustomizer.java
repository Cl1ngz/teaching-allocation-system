package pl.pb.tas.teaching_allocation_system.config;

import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.examples.Example;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;

import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;

import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;

/**
 * Adds the errors that can happen in (almost) every endpoint to every operation, so
 * controllers do not repeat them (SF-60):
 * <ul>
 *   <li>500 INTERNAL_ERROR: any unexpected exception;</li>
 *   <li>503 SERVICE_UNAVAILABLE: the database is unavailable. Operations tagged
 *       "Diagnostics" are skipped, because they do not use the database.</li>
 * </ul>
 * A response already declared on the operation (with @ApiResponse) is never replaced.
 * Both responses use the shared schema ApiErrorResponse and the shared examples
 * registered in {@link OpenApiConfig}.
 */
@Component
public class GlobalErrorResponseCustomizer implements OperationCustomizer {

    static final String PROBLEM_JSON = "application/problem+json";
    static final String ERROR_SCHEMA_REF = "#/components/schemas/ApiErrorResponse";
    static final String DIAGNOSTICS_TAG = "Diagnostics";

    @Override
    public Operation customize(Operation operation, HandlerMethod handlerMethod) {
        ApiResponses responses = operation.getResponses();
        if (responses == null) {
            responses = new ApiResponses();
            operation.setResponses(responses);
        }

        addIfAbsent(responses, ErrorCode.INTERNAL_ERROR, "Unexpected server error",
                OpenApiConfig.EXAMPLE_INTERNAL_ERROR);
        if (!isDiagnostic(operation)) {
            addIfAbsent(responses, ErrorCode.SERVICE_UNAVAILABLE, "Database unavailable",
                    OpenApiConfig.EXAMPLE_SERVICE_UNAVAILABLE);
        }
        return operation;
    }

    private static boolean isDiagnostic(Operation operation) {
        return operation.getTags() != null && operation.getTags().contains(DIAGNOSTICS_TAG);
    }

    private static void addIfAbsent(ApiResponses responses, ErrorCode code, String description, String exampleName) {
        String status = String.valueOf(code.getStatus().value());
        if (responses.containsKey(status)) {
            return;
        }
        Schema<Object> schema = new Schema<>();
        schema.set$ref(ERROR_SCHEMA_REF);
        Example example = new Example();
        example.set$ref(OpenApiConfig.EXAMPLE_REF_PREFIX + exampleName);

        MediaType mediaType = new MediaType().schema(schema).addExamples(code.name(), example);
        responses.addApiResponse(status, new ApiResponse()
                .description(description + " (" + code.name() + ")")
                .content(new Content().addMediaType(PROBLEM_JSON, mediaType)));
    }
}
