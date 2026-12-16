package pl.pb.tas.teaching_allocation_system.config;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;

import pl.pb.tas.teaching_allocation_system.exceptions.FieldErrorCode;

import static org.assertj.core.api.Assertions.assertThat;

class ApiFieldErrorSchemaCustomizerTest {

    private final ApiFieldErrorSchemaCustomizer customizer = new ApiFieldErrorSchemaCustomizer();

    @Test
    @DisplayName("Lists every FieldErrorCode value on ApiFieldError.code")
    @SuppressWarnings("unchecked")
    void listsEveryCode() {
        OpenAPI openApi = openApiWithCodeSchema();
        List<String> expected = java.util.Arrays.stream(FieldErrorCode.values())
                .map(FieldErrorCode::code)
                .toList();

        customizer.customise(openApi);

        Schema<String> code = codeSchema(openApi);
        assertThat(code.getEnum()).containsExactlyInAnyOrderElementsOf(expected);
    }

    @Test
    @DisplayName("Builds a markdown table with every code in the description")
    void buildsDescriptionTable() {
        OpenAPI openApi = openApiWithCodeSchema();

        customizer.customise(openApi);

        String description = codeSchema(openApi).getDescription();
        assertThat(description).contains("| `Exists` |");
        for (FieldErrorCode c : FieldErrorCode.values()) {
            assertThat(description).contains("| `" + c.code() + "` |");
        }
    }

    @Test
    @DisplayName("Does nothing when the schema is missing")
    void toleratesMissingSchema() {
        OpenAPI openApi = new OpenAPI().components(new Components());

        customizer.customise(openApi);

        assertThat(openApi.getComponents().getSchemas()).isNullOrEmpty();
    }

    private static OpenAPI openApiWithCodeSchema() {
        ObjectSchema fieldError = new ObjectSchema();
        fieldError.addProperty("code", new StringSchema().description("old"));
        return new OpenAPI().components(new Components().addSchemas("ApiFieldError", fieldError));
    }

    @SuppressWarnings("unchecked")
    private static Schema<String> codeSchema(OpenAPI openApi) {
        return (Schema<String>) openApi.getComponents().getSchemas()
                .get("ApiFieldError").getProperties().get("code");
    }
}
