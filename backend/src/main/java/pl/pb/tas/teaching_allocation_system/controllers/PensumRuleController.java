package pl.pb.tas.teaching_allocation_system.controllers;

import java.time.LocalDate;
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

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import pl.pb.tas.teaching_allocation_system.exceptions.ApiErrorResponse;
import pl.pb.tas.teaching_allocation_system.models.ClosePensumRuleRequest;
import pl.pb.tas.teaching_allocation_system.models.CreatePensumRuleRequest;
import pl.pb.tas.teaching_allocation_system.models.PensumRuleResponse;
import pl.pb.tas.teaching_allocation_system.models.enums.EmployeeGroup;
import pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType;
import pl.pb.tas.teaching_allocation_system.services.PensumRuleService;

@RestController
@RequestMapping("/api/v1/pensum-rules")
@Tag(name = "Pensum rules", description = "Annual teaching load (pensum) norms versioned in time")
public class PensumRuleController {

    private static final String RULE_EXAMPLE = """
            {
              "id": 1,
              "positionId": 3,
              "positionCode": "ADIUNKT",
              "positionName": "adiunkt",
              "employeeGroup": "RESEARCH_TEACHING",
              "employmentType": "PRIMARY",
              "annualHours": 240.00,
              "validFrom": "2024-10-01",
              "validTo": null
            }
            """;

    private static final String CLOSED_RULE_EXAMPLE = """
            {
              "id": 1,
              "positionId": 3,
              "positionCode": "ADIUNKT",
              "positionName": "adiunkt",
              "employeeGroup": "RESEARCH_TEACHING",
              "employmentType": "PRIMARY",
              "annualHours": 240.00,
              "validFrom": "2024-10-01",
              "validTo": "2026-09-30"
            }
            """;

    private static final String MALFORMED_QUERY_EXAMPLE = """
            {
              "type": "about:blank",
              "title": "Bad Request",
              "status": 400,
              "detail": "The request is malformed or unreadable.",
              "instance": "/api/v1/pensum-rules",
              "code": "MALFORMED_REQUEST",
              "timestamp": "2026-11-25T16:30:05Z",
              "errorId": "6f9619ff-8b86-d011-b42d-00cf4fc964ff"
            }
            """;

    private static final String VALIDATION_ERROR_EXAMPLE = """
            {
              "type": "about:blank",
              "title": "Bad Request",
              "status": 400,
              "detail": "Request validation failed.",
              "instance": "/api/v1/pensum-rules",
              "code": "VALIDATION_ERROR",
              "timestamp": "2026-11-25T16:30:00Z",
              "errorId": "550e8400-e29b-41d4-a716-446655440000",
              "errors": [
                {
                  "field": "annualHours",
                  "code": "DecimalMin",
                  "message": "must be greater than or equal to 0"
                }
              ]
            }
            """;

    private static final String CLOSE_VALIDATION_ERROR_EXAMPLE = """
            {
              "type": "about:blank",
              "title": "Bad Request",
              "status": 400,
              "detail": "Request validation failed.",
              "instance": "/api/v1/pensum-rules/1/close",
              "code": "VALIDATION_ERROR",
              "timestamp": "2026-11-25T16:30:00Z",
              "errorId": "550e8400-e29b-41d4-a716-446655440000",
              "errors": [
                {
                  "field": "validTo",
                  "code": "ValidPeriod",
                  "message": "validTo must be on or after validFrom"
                }
              ]
            }
            """;

    private static final String POSITION_DOES_NOT_EXIST_EXAMPLE = """
            {
              "type": "about:blank",
              "title": "Bad Request",
              "status": 400,
              "detail": "Request validation failed.",
              "instance": "/api/v1/pensum-rules",
              "code": "VALIDATION_ERROR",
              "timestamp": "2026-11-25T16:30:10Z",
              "errorId": "3f2504e0-4f89-11d3-9a0c-0305e82c3301",
              "errors": [
                {
                  "field": "positionId",
                  "code": "Exists",
                  "message": "position does not exist"
                }
              ]
            }
            """;

    private static final String RULE_NOT_FOUND_EXAMPLE = """
            {
              "type": "about:blank",
              "title": "Not Found",
              "status": 404,
              "detail": "Pensum rule not found.",
              "instance": "/api/v1/pensum-rules/999/close",
              "code": "NOT_FOUND",
              "timestamp": "2026-11-25T16:30:10Z",
              "errorId": "3f2504e0-4f89-11d3-9a0c-0305e82c3301"
            }
            """;

    private static final String OVERLAP_CONFLICT_EXAMPLE = """
            {
              "type": "about:blank",
              "title": "Conflict",
              "status": 409,
              "detail": "The pensum rule overlaps an existing rule for the same position, employee group and employment type.",
              "instance": "/api/v1/pensum-rules",
              "code": "CONFLICT",
              "timestamp": "2026-11-25T16:30:20Z",
              "errorId": "c9bf9e57-1685-4c89-bafb-ff5af830be8a"
            }
            """;

    private static final String ALREADY_CLOSED_CONFLICT_EXAMPLE = """
            {
              "type": "about:blank",
              "title": "Conflict",
              "status": 409,
              "detail": "The pensum rule is already closed. Create a new rule instead of editing a closed one.",
              "instance": "/api/v1/pensum-rules/1/close",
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
              "instance": "/api/v1/pensum-rules",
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
              "instance": "/api/v1/pensum-rules",
              "code": "INTERNAL_ERROR",
              "timestamp": "2026-11-25T16:30:30Z",
              "errorId": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d"
            }
            """;

    private final PensumRuleService pensumRuleService;

    public PensumRuleController(PensumRuleService pensumRuleService) {
        this.pensumRuleService = pensumRuleService;
    }

    @GetMapping
    @Operation(
            summary = "List pensum rules",
            description = "Returns pensum rules filtered optionally by validity date, position, employee group and employment type.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Matching pensum rules",
                    content = @Content(mediaType = "application/json",
                            array = @ArraySchema(schema = @Schema(implementation = PensumRuleResponse.class)),
                            examples = @ExampleObject(value = "[" + RULE_EXAMPLE + "]"))),
            @ApiResponse(responseCode = "400", description = "Malformed query parameter (MALFORMED_REQUEST)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = MALFORMED_QUERY_EXAMPLE))),
            @ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = SERVICE_UNAVAILABLE_EXAMPLE))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = INTERNAL_ERROR_EXAMPLE)))
    })
    public List<PensumRuleResponse> getRules(
            @Parameter(description = "Return only rules in force on this date (YYYY-MM-DD).", example = "2026-12-06")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate validOn,
            @Parameter(description = "Filter by position id.", example = "3")
            @RequestParam(required = false) Long positionId,
            @Parameter(description = "Filter by employee group.", example = "RESEARCH_TEACHING")
            @RequestParam(required = false) EmployeeGroup employeeGroup,
            @Parameter(description = "Filter by employment type.", example = "PRIMARY")
            @RequestParam(required = false) EmploymentType employmentType) {
        return pensumRuleService.getRules(validOn, positionId, employeeGroup, employmentType);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            summary = "Create a pensum rule",
            description = "Creates a new pensum rule. Validity periods for the same (positionId, employeeGroup, employmentType) "
                    + "must not overlap. To change an existing open rule, close it first and create a new rule starting the next day.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Pensum rule created",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = PensumRuleResponse.class),
                            examples = @ExampleObject(value = RULE_EXAMPLE))),
            @ApiResponse(responseCode = "400",
                    description = "Invalid or malformed request, or position does not exist (VALIDATION_ERROR, MALFORMED_REQUEST)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "Invalid field", value = VALIDATION_ERROR_EXAMPLE),
                                    @ExampleObject(name = "Position does not exist", value = POSITION_DOES_NOT_EXIST_EXAMPLE)
                            })),
            @ApiResponse(responseCode = "409", description = "Validity period overlaps an existing rule (CONFLICT)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = OVERLAP_CONFLICT_EXAMPLE))),
            @ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = SERVICE_UNAVAILABLE_EXAMPLE))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = INTERNAL_ERROR_EXAMPLE)))
    })
    public PensumRuleResponse createRule(@Valid @RequestBody CreatePensumRuleRequest request) {
        return pensumRuleService.createRule(request);
    }

    @PostMapping("/{id}/close")
    @Operation(
            summary = "Close an open pensum rule",
            description = "Sets validTo on an open pensum rule. Existing rules are never edited in place; "
                    + "after closing a rule, create a new rule starting from the next day.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Pensum rule closed",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = PensumRuleResponse.class),
                            examples = @ExampleObject(value = CLOSED_RULE_EXAMPLE))),
            @ApiResponse(responseCode = "400", description = "Invalid validTo or malformed request (VALIDATION_ERROR, MALFORMED_REQUEST)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = CLOSE_VALIDATION_ERROR_EXAMPLE))),
            @ApiResponse(responseCode = "404", description = "Pensum rule not found (NOT_FOUND)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = RULE_NOT_FOUND_EXAMPLE))),
            @ApiResponse(responseCode = "409", description = "Pensum rule is already closed (CONFLICT)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = ALREADY_CLOSED_CONFLICT_EXAMPLE))),
            @ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = SERVICE_UNAVAILABLE_EXAMPLE))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = INTERNAL_ERROR_EXAMPLE)))
    })
    public PensumRuleResponse closeRule(
            @Parameter(description = "Pensum rule id", example = "1") @PathVariable Long id,
            @Valid @RequestBody ClosePensumRuleRequest request) {
        return pensumRuleService.closeRule(id, request);
    }
}
