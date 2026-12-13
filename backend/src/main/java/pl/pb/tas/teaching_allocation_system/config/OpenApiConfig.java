package pl.pb.tas.teaching_allocation_system.config;

import java.util.Arrays;
import java.util.stream.Collectors;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Schema;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import pl.pb.tas.teaching_allocation_system.exceptions.ApiFieldError;
import pl.pb.tas.teaching_allocation_system.exceptions.FieldErrorCode;

@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI teachingAllocationOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Teaching Allocation System API")
                .version("v1")
                .description("REST API for managing academic teaching workloads."));
    }

    /**
     * Shows every validation code from {@link FieldErrorCode} on {@code ApiFieldError.code}:
     * as the enum of the property and as a table in its description (SF-30).
     */
    @Bean
    OpenApiCustomizer fieldErrorCodeCatalog() {
        return OpenApiConfig::documentFieldErrorCodes;
    }

    // The swagger models use raw Schema types for properties.
    @SuppressWarnings({ "rawtypes", "unchecked" })
    private static void documentFieldErrorCodes(OpenAPI openApi) {
        if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
            return;
        }
        Schema fieldError = openApi.getComponents().getSchemas().get(ApiFieldError.class.getSimpleName());
        if (fieldError == null || fieldError.getProperties() == null) {
            return;
        }
        Schema code = (Schema) fieldError.getProperties().get("code");
        if (code == null) {
            return;
        }
        code.setEnum(Arrays.stream(FieldErrorCode.values()).map(FieldErrorCode::code).toList());
        code.setDescription(codeDescription());
    }

    private static String codeDescription() {
        String rows = Arrays.stream(FieldErrorCode.values())
                .map(code -> "| `" + code.code() + "` | " + code.description() + " |")
                .collect(Collectors.joining("\n"));
        return "Validation code. The frontend builds the user message from this code (not from `message`). "
                + "Bean Validation codes are the names of the constraint annotations; the limits of a field "
                + "(maxLength, minimum, ...) are in the request schema. The other codes come from the services.\n\n"
                + "| Code | Meaning |\n"
                + "|---|---|\n"
                + rows;
    }
}
