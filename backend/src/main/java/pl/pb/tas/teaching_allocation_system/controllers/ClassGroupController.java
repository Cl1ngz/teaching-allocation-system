package pl.pb.tas.teaching_allocation_system.controllers;

import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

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

import pl.pb.tas.teaching_allocation_system.exceptions.ApiErrorResponse;
import pl.pb.tas.teaching_allocation_system.models.ClassGroupListItem;
import pl.pb.tas.teaching_allocation_system.models.CreateClassGroupRequest;
import pl.pb.tas.teaching_allocation_system.models.GenerateClassGroupsRequest;
import pl.pb.tas.teaching_allocation_system.models.UpdateClassGroupRequest;
import pl.pb.tas.teaching_allocation_system.services.ClassGroupService;

@RestController
@RequestMapping(ClassGroupController.API_V1)
@Validated
@Tag(name = "Class groups", description = "Groups of an offered course and their assignment cover")
public class ClassGroupController {

	static final String API_V1 = "/api/v1";
	private static final String CLASS_GROUP_BY_ID_PATH = "/class-groups/{id}";

	private static final String GROUP_EXAMPLE = """
			{
			  "id": 11,
			  "offeringId": 3,
			  "classTypeId": 3,
			  "classTypeCode": "LAB",
			  "groupCode": "L1",
			  "hours": 30.00,
			  "studentCount": 24,
			  "allocationPercent": 0.00,
			  "unallocatedHours": 30.00,
			  "version": 0
			}
			""";

	private final ClassGroupService classGroupService;

	public ClassGroupController(ClassGroupService classGroupService) {
		this.classGroupService = classGroupService;
	}

	@PostMapping("/offerings/{id}/groups")
	@Operation(summary = "Add a group to an offering",
			description = "Creates one group of the given class type. The course must have planned hours "
					+ "for the class type; when the request carries no hours, those planned hours are used. "
					+ "CLOSED offerings take no new groups.")
	@ApiResponses({
			@ApiResponse(responseCode = "201", description = "Group created. The Location header points to it",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = ClassGroupListItem.class),
							examples = @ExampleObject(value = GROUP_EXAMPLE))),
			@ApiResponse(responseCode = "400",
					description = "Invalid body, the class type does not exist or the course does not have it "
							+ "(VALIDATION_ERROR, with errors[])",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "No offering with this id (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "409",
					description = "The offering is closed or the group code already exists (CONFLICT)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = """
									{
									  "type": "about:blank",
									  "title": "Conflict",
									  "status": 409,
									  "detail": "Group code L1 already exists for this class type in the offering.",
									  "instance": "/api/v1/offerings/3/groups",
									  "code": "CONFLICT",
									  "timestamp": "2026-12-07T10:00:00Z",
									  "errorId": "c9bf9e57-168c-4c89-bafb-ff5af830be8a"
									}
									"""))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public ResponseEntity<ClassGroupListItem> createGroup(
			@Parameter(description = "Offering id.") @PathVariable long id,
			@Valid @RequestBody CreateClassGroupRequest request) {
		ClassGroupListItem created = classGroupService.createGroup(id, request);
		return ResponseEntity
				.created(ServletUriComponentsBuilder.fromCurrentContextPath()
						.path(API_V1)
						.path(CLASS_GROUP_BY_ID_PATH)
						.buildAndExpand(created.id())
						.toUri())
				.body(created);
	}

	@PostMapping("/offerings/{id}/groups/generate")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Generate groups from a pattern",
			description = "Creates count groups named codePrefix + 1 .. codePrefix + count (prefix L, "
					+ "count 4: L1, L2, L3, L4). All-or-nothing: if any of the codes already exists for "
					+ "the class type in the offering, nothing is created.")
	@ApiResponses({
			@ApiResponse(responseCode = "201", description = "All groups created",
					content = @Content(mediaType = "application/json",
							array = @ArraySchema(schema = @Schema(implementation = ClassGroupListItem.class)),
							examples = @ExampleObject(value = "[" + GROUP_EXAMPLE + "]"))),
			@ApiResponse(responseCode = "400",
					description = "Invalid body, the class type does not exist or the course does not have it "
							+ "(VALIDATION_ERROR, with errors[])",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "No offering with this id (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "409",
					description = "The offering is closed or a generated code already exists (CONFLICT)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public List<ClassGroupListItem> generateGroups(
			@Parameter(description = "Offering id.") @PathVariable long id,
			@Valid @RequestBody GenerateClassGroupsRequest request) {
		return classGroupService.generateGroups(id, request);
	}

	@GetMapping("/offerings/{id}/groups")
	@Operation(summary = "List the groups of an offering",
			description = "All groups of the offering, ordered by class type and code, with the summed "
					+ "DRAFT and APPROVED assignment shares (allocationPercent) and the hours not covered "
					+ "by them (unallocatedHours). CANCELLED assignments are ignored.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Groups with their assignment cover",
					content = @Content(mediaType = "application/json",
							array = @ArraySchema(schema = @Schema(implementation = ClassGroupListItem.class)),
							examples = @ExampleObject(value = "[" + GROUP_EXAMPLE + "]"))),
			@ApiResponse(responseCode = "404", description = "No offering with this id (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public List<ClassGroupListItem> getGroups(
			@Parameter(description = "Offering id.") @PathVariable long id) {
		return classGroupService.getGroups(id);
	}

	@GetMapping(CLASS_GROUP_BY_ID_PATH)
	@Operation(summary = "Group details",
			description = "One group with its class type, the summed DRAFT and APPROVED assignment shares "
					+ "and the unallocated hours, the same data as one item of the offering's group list. "
					+ "The version is the one to send when editing the group.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "The group with its assignment cover",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = ClassGroupListItem.class),
							examples = @ExampleObject(value = GROUP_EXAMPLE))),
			@ApiResponse(responseCode = "400", description = "Malformed id (MALFORMED_REQUEST)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "No group with this id (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public ClassGroupListItem getGroup(@Parameter(description = "Class group id.") @PathVariable long id) {
		return classGroupService.getGroup(id);
	}

	@PutMapping(CLASS_GROUP_BY_ID_PATH)
	@Operation(summary = "Edit a group",
			description = "Changes the hours and the student count. The version must match the group's "
					+ "current version, otherwise the request is rejected as stale.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Group updated, the response carries the new version",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = ClassGroupListItem.class),
							examples = @ExampleObject(value = GROUP_EXAMPLE))),
			@ApiResponse(responseCode = "400", description = "Invalid body (VALIDATION_ERROR, with errors[])",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "No group with this id (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "409",
					description = "Stale version: the group was changed by someone else (CONFLICT)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = """
									{
									  "type": "about:blank",
									  "title": "Conflict",
									  "status": 409,
									  "detail": "The class group was changed by someone else. Reload it and try again.",
									  "instance": "/api/v1/class-groups/11",
									  "code": "CONFLICT",
									  "timestamp": "2026-12-07T10:00:00Z",
									  "errorId": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d"
									}
									"""))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public ClassGroupListItem updateGroup(
			@Parameter(description = "Class group id.") @PathVariable long id,
			@Valid @RequestBody UpdateClassGroupRequest request) {
		return classGroupService.updateGroup(id, request);
	}
}
