package pl.pb.tas.teaching_allocation_system.controllers;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import pl.pb.tas.teaching_allocation_system.exceptions.ApiErrorResponse;
import pl.pb.tas.teaching_allocation_system.models.AcademicDegreeResponse;
import pl.pb.tas.teaching_allocation_system.models.ClassTypeResponse;
import pl.pb.tas.teaching_allocation_system.models.DutyTypeResponse;
import pl.pb.tas.teaching_allocation_system.models.PositionResponse;
import pl.pb.tas.teaching_allocation_system.services.DictionaryService;

/**
 * Read-only dictionaries for selection fields. Only GET is supported; other
 * methods return 405 METHOD_NOT_ALLOWED.
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Dictionaries", description = "Dictionary values for selection fields (read-only)")
@ApiResponses({
        @ApiResponse(responseCode = "405", description = "The HTTP method is not allowed; dictionaries are read-only (METHOD_NOT_ALLOWED)",
                content = @Content(mediaType = "application/problem+json",
                        schema = @Schema(implementation = ApiErrorResponse.class),
                        examples = @ExampleObject(value = """
                                {
                                  "type": "about:blank",
                                  "title": "Method Not Allowed",
                                  "status": 405,
                                  "detail": "The HTTP method is not allowed for this resource.",
                                  "instance": "/api/v1/academic-degrees",
                                  "code": "METHOD_NOT_ALLOWED",
                                  "timestamp": "2026-11-25T16:30:15Z",
                                  "errorId": "c9bf9e57-1685-4c89-bafb-ff5af830be8a"
                                }
                                """))),
        @ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
                content = @Content(mediaType = "application/problem+json",
                        schema = @Schema(implementation = ApiErrorResponse.class),
                        examples = @ExampleObject(value = """
                                {
                                  "type": "about:blank",
                                  "title": "Service Unavailable",
                                  "status": 503,
                                  "detail": "The service is temporarily unavailable. Try again later.",
                                  "instance": "/api/v1/academic-degrees",
                                  "code": "SERVICE_UNAVAILABLE",
                                  "timestamp": "2026-11-25T16:30:25Z",
                                  "errorId": "f47ac10b-58cc-4372-a567-0e02b2c3d479"
                                }
                                """))),
        @ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
                content = @Content(mediaType = "application/problem+json",
                        schema = @Schema(implementation = ApiErrorResponse.class),
                        examples = @ExampleObject(value = """
                                {
                                  "type": "about:blank",
                                  "title": "Internal Server Error",
                                  "status": 500,
                                  "detail": "An unexpected error occurred.",
                                  "instance": "/api/v1/academic-degrees",
                                  "code": "INTERNAL_ERROR",
                                  "timestamp": "2026-11-25T16:30:30Z",
                                  "errorId": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d"
                                }
                                """)))
})
public class DictionaryController {

    private final DictionaryService dictionaryService;

    public DictionaryController(DictionaryService dictionaryService) {
        this.dictionaryService = dictionaryService;
    }

    @GetMapping("/academic-degrees")
    @Operation(
            summary = "List academic degrees",
            description = "Returns all academic degrees sorted by rankOrder (ascending). No pagination.")
    @ApiResponse(responseCode = "200", description = "All academic degrees",
            content = @Content(mediaType = "application/json",
                    array = @ArraySchema(schema = @Schema(implementation = AcademicDegreeResponse.class)),
                    examples = @ExampleObject(value = """
                            [
                              { "id": 1, "code": "MGR", "name": "magister", "rankOrder": 10 },
                              { "id": 2, "code": "DR", "name": "doktor", "rankOrder": 20 }
                            ]
                            """)))
    public List<AcademicDegreeResponse> getAcademicDegrees() {
        return dictionaryService.getAcademicDegrees();
    }

    @GetMapping("/positions")
    @Operation(
            summary = "List positions",
            description = "Returns all positions sorted by name (ascending). No pagination.")
    @ApiResponse(responseCode = "200", description = "All positions",
            content = @Content(mediaType = "application/json",
                    array = @ArraySchema(schema = @Schema(implementation = PositionResponse.class)),
                    examples = @ExampleObject(value = """
                            [
                              { "id": 3, "code": "ADIUNKT", "name": "adiunkt" },
                              { "id": 4, "code": "ASYSTENT", "name": "asystent" }
                            ]
                            """)))
    public List<PositionResponse> getPositions() {
        return dictionaryService.getPositions();
    }

    @GetMapping("/class-types")
    @Operation(
            summary = "List class types",
            description = "Returns all class types (forms of classes) with their hour weight, sorted by id. No pagination.")
    @ApiResponse(responseCode = "200", description = "All class types",
            content = @Content(mediaType = "application/json",
                    array = @ArraySchema(schema = @Schema(implementation = ClassTypeResponse.class)),
                    examples = @ExampleObject(value = """
                            [
                              { "id": 1, "code": "LECTURE", "name": "wykład", "hourWeight": 1.00 },
                              { "id": 2, "code": "TUTORIAL", "name": "ćwiczenia", "hourWeight": 1.00 }
                            ]
                            """)))
    public List<ClassTypeResponse> getClassTypes() {
        return dictionaryService.getClassTypes();
    }

    @GetMapping("/duty-types")
    @Operation(
            summary = "List duty types",
            description = "Returns all additional duty types with their category and default pensum reduction, sorted by id. No pagination.")
    @ApiResponse(responseCode = "200", description = "All duty types",
            content = @Content(mediaType = "application/json",
                    array = @ArraySchema(schema = @Schema(implementation = DutyTypeResponse.class)),
                    examples = @ExampleObject(value = """
                            [
                              { "id": 1, "code": "DEAN", "name": "dziekan", "category": "ADMINISTRATIVE", "defaultReductionHours": 120.00 },
                              { "id": 2, "code": "VICE_DEAN", "name": "prodziekan", "category": "ADMINISTRATIVE", "defaultReductionHours": 90.00 }
                            ]
                            """)))
    public List<DutyTypeResponse> getDutyTypes() {
        return dictionaryService.getDutyTypes();
    }
}
