package pl.pb.tas.teaching_allocation_system.controllers;

import java.net.URI;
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

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import pl.pb.tas.teaching_allocation_system.exceptions.ApiErrorResponse;
import pl.pb.tas.teaching_allocation_system.models.CreateOrganizationalUnitRequest;
import pl.pb.tas.teaching_allocation_system.models.OrganizationalUnitDetail;
import pl.pb.tas.teaching_allocation_system.models.OrganizationalUnitNode;
import pl.pb.tas.teaching_allocation_system.models.UpdateOrganizationalUnitRequest;
import pl.pb.tas.teaching_allocation_system.models.enums.UnitType;
import pl.pb.tas.teaching_allocation_system.services.OrganizationalUnitService;

@RestController
@RequestMapping("/api/v1/organizational-units")
@Tag(name = "Organizational units", description = "University organizational hierarchy: faculty -> department -> division")
public class OrganizationalUnitController {

    private static final String TREE_EXAMPLE = """
            [
              {
                "id": 1,
                "unitType": "FACULTY",
                "name": "Wydział Informatyki",
                "shortName": "WI",
                "usosId": "DEV-W1",
                "active": true,
                "parentId": null,
                "children": [
                  {
                    "id": 3,
                    "unitType": "DEPARTMENT",
                    "name": "Katedra Oprogramowania",
                    "shortName": "KO",
                    "usosId": "DEV-K11",
                    "active": true,
                    "parentId": 1,
                    "children": []
                  }
                ]
              }
            ]
            """;

    private static final String DETAIL_EXAMPLE = """
            {
              "id": 3,
              "unitType": "DEPARTMENT",
              "name": "Katedra Oprogramowania",
              "shortName": "KO",
              "usosId": "DEV-K11",
              "active": true,
              "parent": {
                "id": 1,
                "unitType": "FACULTY",
                "name": "Wydział Informatyki",
                "shortName": "WI"
              },
              "currentEmploymentsCount": 2
            }
            """;

    private static final String VALIDATION_ERROR_EXAMPLE = """
            {
              "type": "about:blank",
              "title": "Bad Request",
              "status": 400,
              "detail": "A division (DIVISION) must have a parent of type DEPARTMENT, got: FACULTY.",
              "instance": "/api/v1/organizational-units",
              "code": "VALIDATION_ERROR",
              "timestamp": "2026-12-06T19:30:00Z",
              "errorId": "550e8400-e29b-41d4-a716-446655440000",
              "errors": [
                {
                  "field": "parentId",
                  "code": "InvalidParentType",
                  "message": "A division (DIVISION) must have a parent of type DEPARTMENT, got: FACULTY."
                }
              ]
            }
            """;

    private static final String NOT_FOUND_EXAMPLE = """
            {
              "type": "about:blank",
              "title": "Not Found",
              "status": 404,
              "detail": "Organizational unit 99 does not exist.",
              "instance": "/api/v1/organizational-units/99",
              "code": "NOT_FOUND",
              "timestamp": "2026-12-06T19:30:10Z",
              "errorId": "3f2504e0-4f89-11d3-9a0c-0305e82c3301"
            }
            """;

    private static final String CONFLICT_EXAMPLE = """
            {
              "type": "about:blank",
              "title": "Conflict",
              "status": 409,
              "detail": "Moving this unit under the selected parent would create a cycle.",
              "instance": "/api/v1/organizational-units/3",
              "code": "CONFLICT",
              "timestamp": "2026-12-06T19:30:20Z",
              "errorId": "c9bf9e57-1685-4c89-bafb-ff5af830be8a"
            }
            """;

    private static final String SERVICE_UNAVAILABLE_EXAMPLE = """
            {
              "type": "about:blank",
              "title": "Service Unavailable",
              "status": 503,
              "detail": "The service is temporarily unavailable. Try again later.",
              "instance": "/api/v1/organizational-units",
              "code": "SERVICE_UNAVAILABLE",
              "timestamp": "2026-12-06T19:30:25Z",
              "errorId": "f47ac10b-58cc-4372-a567-0e02b2c3d479"
            }
            """;

    private static final String INTERNAL_ERROR_EXAMPLE = """
            {
              "type": "about:blank",
              "title": "Internal Server Error",
              "status": 500,
              "detail": "An unexpected error occurred.",
              "instance": "/api/v1/organizational-units",
              "code": "INTERNAL_ERROR",
              "timestamp": "2026-12-06T19:30:30Z",
              "errorId": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d"
            }
            """;

    private final OrganizationalUnitService unitService;

    public OrganizationalUnitController(OrganizationalUnitService unitService) {
        this.unitService = unitService;
    }

    @GetMapping
    @Operation(
            summary = "List organizational units",
            description = "Returns the organizational hierarchy as a nested tree (view=tree, default) "
                    + "or a flat list with parentId (view=flat). Built in a single database query.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Organizational units in tree or flat view",
                    content = @Content(mediaType = "application/json",
                            array = @ArraySchema(schema = @Schema(implementation = OrganizationalUnitNode.class)),
                            examples = @ExampleObject(value = TREE_EXAMPLE))),
            @ApiResponse(responseCode = "400", description = "Invalid view or query parameter (VALIDATION_ERROR, MALFORMED_REQUEST)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = VALIDATION_ERROR_EXAMPLE))),
            @ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = SERVICE_UNAVAILABLE_EXAMPLE))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = INTERNAL_ERROR_EXAMPLE)))
    })
    public List<OrganizationalUnitNode> getUnits(
            @Parameter(description = "Response shape: tree (nested children) or flat (with parentId).",
                    schema = @Schema(allowableValues = { "tree", "flat" }, defaultValue = "tree"))
            @RequestParam(defaultValue = "tree") String view,
            @Parameter(description = "Filter by unit type.", example = "DEPARTMENT")
            @RequestParam(required = false) UnitType type,
            @Parameter(description = "Filter by active flag.", example = "true")
            @RequestParam(required = false) Boolean active) {
        return unitService.getUnits(view, type, active);
    }

    @GetMapping("/{id}")
    @Operation(
            summary = "Get organizational unit details",
            description = "Returns a single organizational unit with its parent summary and number of current employments.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Organizational unit details",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = OrganizationalUnitDetail.class),
                            examples = @ExampleObject(value = DETAIL_EXAMPLE))),
            @ApiResponse(responseCode = "400", description = "Malformed id (MALFORMED_REQUEST)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Organizational unit not found (NOT_FOUND)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = NOT_FOUND_EXAMPLE))),
            @ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = SERVICE_UNAVAILABLE_EXAMPLE))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = INTERNAL_ERROR_EXAMPLE)))
    })
    public OrganizationalUnitDetail getUnit(
            @Parameter(description = "Organizational unit id", example = "3") @PathVariable Long id) {
        return unitService.getUnit(id);
    }

    @PostMapping
    @Operation(
            summary = "Create an organizational unit",
            description = "Creates a faculty, department or division. Validates parent type hierarchy "
                    + "(FACULTY has no parent, DEPARTMENT under FACULTY, DIVISION under DEPARTMENT) and USOS id uniqueness.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Organizational unit created",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = OrganizationalUnitDetail.class),
                            examples = @ExampleObject(value = DETAIL_EXAMPLE))),
            @ApiResponse(responseCode = "400", description = "Invalid body or invalid parent type (VALIDATION_ERROR, MALFORMED_REQUEST)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = VALIDATION_ERROR_EXAMPLE))),
            @ApiResponse(responseCode = "404", description = "Parent unit not found (NOT_FOUND)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = NOT_FOUND_EXAMPLE))),
            @ApiResponse(responseCode = "409", description = "Duplicate USOS id or inactive parent unit (CONFLICT)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = CONFLICT_EXAMPLE))),
            @ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = SERVICE_UNAVAILABLE_EXAMPLE))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = INTERNAL_ERROR_EXAMPLE)))
    })
    public ResponseEntity<OrganizationalUnitDetail> createUnit(
            @Valid @RequestBody CreateOrganizationalUnitRequest request) {
        OrganizationalUnitDetail created = unitService.createUnit(request);
        return ResponseEntity
                .created(URI.create("/api/v1/organizational-units/" + created.id()))
                .body(created);
    }

    @PutMapping("/{id}")
    @Operation(
            summary = "Update an organizational unit",
            description = "Updates fields of an organizational unit, including moving it under a new parent. "
                    + "Rejects cycles with 409 CONFLICT and invalid parent types with 400 VALIDATION_ERROR.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Organizational unit updated",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = OrganizationalUnitDetail.class),
                            examples = @ExampleObject(value = DETAIL_EXAMPLE))),
            @ApiResponse(responseCode = "400", description = "Invalid body or invalid parent type (VALIDATION_ERROR, MALFORMED_REQUEST)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = VALIDATION_ERROR_EXAMPLE))),
            @ApiResponse(responseCode = "404", description = "Unit or parent unit not found (NOT_FOUND)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = NOT_FOUND_EXAMPLE))),
            @ApiResponse(responseCode = "409", description = "Cycle detected, duplicate USOS id, inactive parent or type change with children (CONFLICT)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = CONFLICT_EXAMPLE))),
            @ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = SERVICE_UNAVAILABLE_EXAMPLE))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = INTERNAL_ERROR_EXAMPLE)))
    })
    public OrganizationalUnitDetail updateUnit(
            @Parameter(description = "Organizational unit id", example = "3") @PathVariable Long id,
            @Valid @RequestBody UpdateOrganizationalUnitRequest request) {
        return unitService.updateUnit(id, request);
    }

    @PostMapping("/{id}/deactivate")
    @Operation(
            summary = "Deactivate an organizational unit",
            description = "Deactivates a unit. Rejected with 409 CONFLICT if the unit is already inactive, "
                    + "has active child units or has current employments.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Organizational unit deactivated",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = OrganizationalUnitDetail.class),
                            examples = @ExampleObject(value = DETAIL_EXAMPLE))),
            @ApiResponse(responseCode = "400", description = "Malformed id (MALFORMED_REQUEST)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Organizational unit not found (NOT_FOUND)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = NOT_FOUND_EXAMPLE))),
            @ApiResponse(responseCode = "409", description = "Unit already inactive, has active child units or current employments (CONFLICT)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = CONFLICT_EXAMPLE))),
            @ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = SERVICE_UNAVAILABLE_EXAMPLE))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = INTERNAL_ERROR_EXAMPLE)))
    })
    public OrganizationalUnitDetail deactivateUnit(
            @Parameter(description = "Organizational unit id", example = "3") @PathVariable Long id) {
        return unitService.deactivateUnit(id);
    }

    @PostMapping("/{id}/activate")
    @Operation(
            summary = "Activate an organizational unit",
            description = "Activates an inactive unit. Rejected with 409 CONFLICT if the unit is already active "
                    + "or its parent unit is inactive.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Organizational unit activated",
                    content = @Content(mediaType = "application/json",
                            schema = @Schema(implementation = OrganizationalUnitDetail.class),
                            examples = @ExampleObject(value = DETAIL_EXAMPLE))),
            @ApiResponse(responseCode = "400", description = "Malformed id (MALFORMED_REQUEST)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "Organizational unit not found (NOT_FOUND)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = NOT_FOUND_EXAMPLE))),
            @ApiResponse(responseCode = "409", description = "Unit already active or parent is inactive (CONFLICT)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = CONFLICT_EXAMPLE))),
            @ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = SERVICE_UNAVAILABLE_EXAMPLE))),
            @ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
                    content = @Content(mediaType = "application/problem+json",
                            schema = @Schema(implementation = ApiErrorResponse.class),
                            examples = @ExampleObject(value = INTERNAL_ERROR_EXAMPLE)))
    })
    public OrganizationalUnitDetail activateUnit(
            @Parameter(description = "Organizational unit id", example = "3") @PathVariable Long id) {
        return unitService.activateUnit(id);
    }
}
