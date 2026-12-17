package pl.pb.tas.teaching_allocation_system.config;

import java.util.Arrays;
import java.util.List;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.media.Schema;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.stereotype.Component;

import pl.pb.tas.teaching_allocation_system.exceptions.FieldErrorCode;

/**
 * Documents the allowed values of {@code ApiFieldError.code} in OpenAPI (SF-30), so the
 * schema enum always matches {@link FieldErrorCode} and the description carries the code
 * table. A customizer on purpose: the list stays in sync with the enum without editing
 * ApiFieldError by hand. Previously this was expected from a static @Schema on the record,
 * which was never added (the test was hidden while @Testcontainers skipped without Docker).
 */
@Component
public class ApiFieldErrorSchemaCustomizer implements OpenApiCustomizer {

    @Override
    @SuppressWarnings("unchecked")
    public void customise(OpenAPI openApi) {
        if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
            return;
        }
        Schema<?> schema = openApi.getComponents().getSchemas().get("ApiFieldError");
        if (schema == null || schema.getProperties() == null) {
            return;
        }
        Schema<String> code = (Schema<String>) schema.getProperties().get("code");
        if (code == null) {
            return;
        }
        List<String> codes = Arrays.stream(FieldErrorCode.values())
                .map(FieldErrorCode::code)
                .toList();
        code.setEnum(codes);
        code.setDescription(buildDescription());
    }

    private static String buildDescription() {
        StringBuilder sb = new StringBuilder(
                "Validation constraint code. Values:\n\n| Code | Description |\n|---|---|\n");
        for (FieldErrorCode c : FieldErrorCode.values()) {
            sb.append("| `").append(c.code()).append("` | ")
                    .append(c.description()).append(" |\n");
        }
        return sb.toString();
    }
}
