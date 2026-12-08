package pl.pb.tas.teaching_allocation_system.controllers;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import pl.pb.tas.teaching_allocation_system.exceptions.ApiErrorResponse;
import pl.pb.tas.teaching_allocation_system.models.AcademicYearRequest;
import pl.pb.tas.teaching_allocation_system.models.AcademicYearResponse;
import pl.pb.tas.teaching_allocation_system.models.SemesterRequest;
import pl.pb.tas.teaching_allocation_system.models.SemesterResponse;
import pl.pb.tas.teaching_allocation_system.services.AcademicYearService;

@RestController
@RequestMapping("/api/v1/academic-years")
@Tag(name = "Academic calendar", description = "Academic years and semesters")
public class AcademicYearController {

    private static final String YEAR_EXAMPLE = """
            {
              "id": 1,
              "label": "2026/2027",
              "startDate": "2026-10-01",
              "endDate": "2027-09-30",
              "semesters": [
                { "id": 1, "term": "WINTER", "startDate": "2026-10-01", "endDate": "2027-02-14" },
                { "id": 2, "term": "SUMMER", "startDate": "2027-02-15", "endDate": "2027-09-30" }
              ]
            }
            """;

    private static final String SEMESTER_EXAMPLE = """
            { "id": 1, "term": "WINTER", "startDate": "2026-10-01", "endDate": "2027-02-14" }
            """;

    private static final String VALIDATION_ERROR_EXAMPLE = """
            {
              "type": "about:blank",
              "title": "Bad Request",
              "status": 400,
              "detail": "Request validation failed.",
              "instance": "/api/v1/academic-years",
              "code": "VALIDATION_ERROR",
              "timestamp": "2026-11-25T16:30:00Z",
              "errorId": "550e8400-e29b-41d4-a716-446655440000",
              "errors": [
                {
                  "field": "label",
                  "code": "ConsecutiveYears",
                  "message": "must consist of two consecutive years, e.g. 2026/2027"
                }
              ]
            }
            """;

    private static final String SEMESTER_VALIDATION_ERROR_EXAMPLE = """
            {
              "type": "about:blank",
              "title": "Bad Request",
              "status": 400,
              "detail": "Request validation failed.",
              "instance": "/api/v1/academic-years/1/semesters",
              "code": "VALIDATION_ERROR",
              "timestamp": "2026-11-25T16:30:00Z",
              "errorId": "6f9619ff-8b86-d011-b42d-00cf4fc964ff"
            }
            """;

    private static final String YEAR_NOT_FOUND_EXAMPLE = """
            {
              "type": "about:blank",
              "title": "Not Found",
              "status": 404,
              "detail": "Academic year not found.",
              "instance": "/api/v1/academic-years/99/semesters",
              "code": "NOT_FOUND",
              "timestamp": "2026-11-25T16:30:10Z",
              "errorId": "3f2504e0-4f89-11d3-9a0c-0305e82c3301"
            }
            """;

    private static final String NO_CURRENT_YEAR_EXAMPLE = """
            {
              "type": "about:blank",
              "title": "Not Found",
              "status": 404,
              "detail": "No academic year contains today's date.",
              "instance": "/api/v1/academic-years/current",
              "code": "NOT_FOUND",
              "timestamp": "2026-11-25T16:30:10Z",
              "errorId": "3f2504e0-4f89-11d3-9a0c-0305e82c3301"
            }
            """;

    private static final String YEAR_CONFLICT_EXAMPLE = """
            {
              "type": "about:blank",
              "title": "Conflict",
              "status": 409,
              "detail": "The academic year overlaps an existing academic year.",
              "instance": "/api/v1/academic-years",
              "code": "CONFLICT",
              "timestamp": "2026-11-25T16:30:20Z",
              "errorId": "c9bf9e57-1685-4c89-bafb-ff5af830be8a"
            }
            """;

    private static final String SEMESTER_CONFLICT_EXAMPLE = """
            {
              "type": "about:blank",
              "title": "Conflict",
              "status": 409,
              "detail": "The academic year already has a semester of this term.",
              "instance": "/api/v1/academic-years/1/semesters",
              "code": "CONFLICT",
              "timestamp": "2026-11-25T16:30:20Z",
              "errorId": "c9bf9e57-1685-4c89-bafb-ff5af830be8a"
            }
            """;

    private static final String SERVICE_UNAVAILABLE_EXAMPLE = """
            {
              "type": "about:blank",
              "title": "Service Unavailable",
              "status": 503,
              "detail": "The service is temporarily unavailable. Try again later.",
              "instance": "/api/v1/academic-years",
              "code": "SERVICE_UNAVAILABLE",
              "timestamp": "2026-11-25T16:30:25Z",
              "errorId": "f47ac10b-58cc-4372-a567-0e02b2c3d479"
            }
            """;

    private static final String INTERNAL_ERROR_EXAMPLE = """
            {
              "type": "about:blank",
              "title": "Internal Server Error",
              "status": 500,
              "detail": "An unexpected error occurred.",
              "instance": "/api/v1/academic-years",
              "code": "INTERNAL_ERROR",
              "timestamp": "2026-11-25T16:30:30Z",
              "errorId": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d"
            }
            """;

    private final AcademicYearService academicYearService;

    public AcademicYearController(AcademicYearService academicYearService) {
        this.academicYearService = academicYearService;
    }

    @GetMapping
    @Operation(
            summary = "List academic years",
            description = "Returns all academic years with their semesters, newest first. No pagination.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Academic years with semesters",
                    content = @Content(mediaType = "application/json",
                            array = @ArraySchema(schema = @Schema(implementation = AcademicYearResponse.class)),
                            examples = @ExampleObject(value = "[" + YEAR_EXAMPLE + "]"))),
            @ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = SERVICE_UNAVAILABLE_EXAMPLE))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = INTERNAL_ERROR_EXAMPLE)))
    })
    public List<AcademicYearResponse> getAcademicYears() {
        return academicYearService.getAcademicYears();
    }

    @GetMapping("/current")
    @Operation(
            summary = "Get the current academic year",
            description = "Returns the academic year whose dates contain today's date, with its semesters.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "The current academic year",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = AcademicYearResponse.class),
                            examples = @ExampleObject(value = YEAR_EXAMPLE))),
            @ApiResponse(responseCode = "404", description = "No academic year contains today's date (NOT_FOUND)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = NO_CURRENT_YEAR_EXAMPLE))),
            @ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = SERVICE_UNAVAILABLE_EXAMPLE))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = INTERNAL_ERROR_EXAMPLE)))
    })
    public AcademicYearResponse getCurrentAcademicYear() {
        return academicYearService.getCurrentAcademicYear();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            summary = "Create an academic year",
            description = "Creates an academic year. The label must be YYYY/YYYY with consecutive years, "
                    + "the end date must be after the start date, the label must be unique and the period "
                    + "must not overlap an existing academic year.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Academic year created",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = AcademicYearResponse.class),
                            examples = @ExampleObject(value = YEAR_EXAMPLE))),
            @ApiResponse(responseCode = "400", description = "Invalid or malformed request (VALIDATION_ERROR, MALFORMED_REQUEST)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = VALIDATION_ERROR_EXAMPLE))),
            @ApiResponse(responseCode = "409", description = "Duplicate label or overlapping academic year (CONFLICT)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = YEAR_CONFLICT_EXAMPLE))),
            @ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = SERVICE_UNAVAILABLE_EXAMPLE))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = INTERNAL_ERROR_EXAMPLE)))
    })
    public AcademicYearResponse createAcademicYear(@Valid @RequestBody AcademicYearRequest request) {
        return academicYearService.createAcademicYear(request);
    }

    @PostMapping("/{id}/semesters")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            summary = "Add a semester to an academic year",
            description = "Adds a winter or summer semester. It must lie within the academic year, each term "
                    + "can be used once per year, semesters must not overlap and the winter semester "
                    + "must precede the summer one.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Semester created",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = SemesterResponse.class),
                            examples = @ExampleObject(value = SEMESTER_EXAMPLE))),
            @ApiResponse(responseCode = "400", description = "Invalid request or semester outside the academic year (VALIDATION_ERROR, MALFORMED_REQUEST)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = SEMESTER_VALIDATION_ERROR_EXAMPLE))),
            @ApiResponse(responseCode = "404", description = "Academic year not found (NOT_FOUND)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = YEAR_NOT_FOUND_EXAMPLE))),
            @ApiResponse(responseCode = "409", description = "Duplicate term, overlapping semesters or wrong order (CONFLICT)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = SEMESTER_CONFLICT_EXAMPLE))),
            @ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = SERVICE_UNAVAILABLE_EXAMPLE))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = INTERNAL_ERROR_EXAMPLE)))
    })
    public SemesterResponse addSemester(
            @Parameter(description = "Academic year id", example = "1") @PathVariable Long id,
            @Valid @RequestBody SemesterRequest request) {
        return academicYearService.addSemester(id, request);
    }
}
