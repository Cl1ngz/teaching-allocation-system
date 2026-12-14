package pl.pb.tas.teaching_allocation_system.controllers;

import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import pl.pb.tas.teaching_allocation_system.exceptions.ApiErrorResponse;
import pl.pb.tas.teaching_allocation_system.models.AssignmentItem;
import pl.pb.tas.teaching_allocation_system.models.CreateAssignmentRequest;
import pl.pb.tas.teaching_allocation_system.models.UpdateAssignmentRequest;
import pl.pb.tas.teaching_allocation_system.services.TeachingAssignmentService;

@RestController
@RequestMapping(TeachingAssignmentController.API_V1)
@Tag(name = "Teaching assignments", description = "Teachers assigned to class groups with percentage shares")
public class TeachingAssignmentController {

	static final String API_V1 = "/api/v1";
	private static final String ASSIGNMENT_BY_ID_PATH = "/assignments/{id}";

	private static final String ASSIGNMENT_EXAMPLE = """
			{
			  "id": 15,
			  "classGroupId": 11,
			  "teacherId": 7,
			  "teacherFirstName": "Jan",
			  "teacherLastName": "Kowalski",
			  "offeringId": 3,
			  "courseCode": "INF-BD",
			  "courseName": "Bazy danych",
			  "classTypeCode": "LAB",
			  "classTypeName": "laboratorium",
			  "groupCode": "L1",
			  "groupHours": 30.00,
			  "sharePercent": 50.00,
			  "assignedHours": 15.00,
			  "status": "DRAFT",
			  "version": 0
			}
			""";

	private static final String VALIDATION_ERROR_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Bad Request",
			  "status": 400,
			  "detail": "Request validation failed.",
			  "instance": "/api/v1/class-groups/11/assignments",
			  "code": "VALIDATION_ERROR",
			  "timestamp": "2026-12-07T18:00:00Z",
			  "errorId": "550e8400-e29b-41d4-a716-446655440000",
			  "errors": [
			    {
			      "field": "sharePercent",
			      "code": "DecimalMax",
			      "message": "must be less than or equal to 100"
			    }
			  ]
			}
			""";

	private static final String MALFORMED_REQUEST_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Bad Request",
			  "status": 400,
			  "detail": "The request is malformed or unreadable.",
			  "instance": "/api/v1/teachers/7/assignments",
			  "code": "MALFORMED_REQUEST",
			  "timestamp": "2026-12-07T18:00:05Z",
			  "errorId": "6f9619ff-8b86-d011-b42d-00cf4fc964ff"
			}
			""";

	private static final String GROUP_NOT_FOUND_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Not Found",
			  "status": 404,
			  "detail": "Class group not found.",
			  "instance": "/api/v1/class-groups/99/assignments",
			  "code": "NOT_FOUND",
			  "timestamp": "2026-12-07T18:00:10Z",
			  "errorId": "3f2504e0-4f89-11d3-9a0c-0305e82c3301"
			}
			""";

	private static final String ASSIGNMENT_NOT_FOUND_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Not Found",
			  "status": 404,
			  "detail": "Assignment not found.",
			  "instance": "/api/v1/assignments/99",
			  "code": "NOT_FOUND",
			  "timestamp": "2026-12-07T18:00:10Z",
			  "errorId": "3f2504e0-4f89-11d3-9a0c-0305e82c3301"
			}
			""";

	private static final String TEACHER_OR_SEMESTER_NOT_FOUND_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Not Found",
			  "status": 404,
			  "detail": "Semester not found.",
			  "instance": "/api/v1/teachers/7/assignments",
			  "code": "NOT_FOUND",
			  "timestamp": "2026-12-07T18:00:10Z",
			  "errorId": "3f2504e0-4f89-11d3-9a0c-0305e82c3301"
			}
			""";

	private static final String SHARE_LIMIT_CONFLICT_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Conflict",
			  "status": 409,
			  "detail": "The shares of the group would sum to 120%; the limit is 100%.",
			  "instance": "/api/v1/class-groups/11/assignments",
			  "code": "CONFLICT",
			  "timestamp": "2026-12-07T18:00:20Z",
			  "errorId": "c9bf9e57-1685-4c89-bafb-ff5af830be8a"
			}
			""";

	private static final String DEGREE_CONFLICT_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Conflict",
			  "status": 409,
			  "detail": "Course INF-BD requires at least the degree 'doktor'; the teacher has 'magister'.",
			  "instance": "/api/v1/class-groups/11/assignments",
			  "code": "CONFLICT",
			  "timestamp": "2026-12-07T18:00:20Z",
			  "errorId": "c9bf9e57-1685-4c89-bafb-ff5af830be8a"
			}
			""";

	private static final String INACTIVE_TEACHER_CONFLICT_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Conflict",
			  "status": 409,
			  "detail": "The teacher is inactive and cannot be assigned.",
			  "instance": "/api/v1/class-groups/11/assignments",
			  "code": "CONFLICT",
			  "timestamp": "2026-12-07T18:00:20Z",
			  "errorId": "c9bf9e57-1685-4c89-bafb-ff5af830be8a"
			}
			""";

	private static final String DUPLICATE_CONFLICT_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Conflict",
			  "status": 409,
			  "detail": "The request conflicts with the current state of the resource.",
			  "instance": "/api/v1/class-groups/11/assignments",
			  "code": "CONFLICT",
			  "timestamp": "2026-12-07T18:00:20Z",
			  "errorId": "c9bf9e57-1685-4c89-bafb-ff5af830be8a"
			}
			""";

	private static final String CLOSED_OFFERING_CONFLICT_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Conflict",
			  "status": 409,
			  "detail": "The offering of group L1 is closed; its assignments are read-only. Reopen the offering to change them.",
			  "instance": "/api/v1/class-groups/11/assignments",
			  "code": "CONFLICT",
			  "timestamp": "2026-12-07T18:00:20Z",
			  "errorId": "c9bf9e57-1685-4c89-bafb-ff5af830be8a"
			}
			""";

	private static final String VERSION_CONFLICT_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Conflict",
			  "status": 409,
			  "detail": "The assignment was changed by someone else. Reload it and try again.",
			  "instance": "/api/v1/assignments/15",
			  "code": "CONFLICT",
			  "timestamp": "2026-12-07T18:00:20Z",
			  "errorId": "c9bf9e57-1685-4c89-bafb-ff5af830be8a"
			}
			""";

	private static final String NOT_DRAFT_CONFLICT_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Conflict",
			  "status": 409,
			  "detail": "Only DRAFT assignments can be cancelled; this one is APPROVED.",
			  "instance": "/api/v1/assignments/15/cancel",
			  "code": "CONFLICT",
			  "timestamp": "2026-12-07T18:00:20Z",
			  "errorId": "c9bf9e57-1685-4c89-bafb-ff5af830be8a"
			}
			""";

	private static final String APPROVAL_SUM_CONFLICT_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Conflict",
			  "status": 409,
			  "detail": "The shares of group L1 sum to 80%; approval requires exactly 100%.",
			  "instance": "/api/v1/class-groups/11/assignments/approve",
			  "code": "CONFLICT",
			  "timestamp": "2026-12-07T18:00:20Z",
			  "errorId": "c9bf9e57-1685-4c89-bafb-ff5af830be8a"
			}
			""";

	private static final String NOTHING_TO_APPROVE_CONFLICT_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Conflict",
			  "status": 409,
			  "detail": "Group L1 has no DRAFT assignments to approve.",
			  "instance": "/api/v1/class-groups/11/assignments/approve",
			  "code": "CONFLICT",
			  "timestamp": "2026-12-07T18:00:20Z",
			  "errorId": "c9bf9e57-1685-4c89-bafb-ff5af830be8a"
			}
			""";

	private static final String SERVICE_UNAVAILABLE_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Service Unavailable",
			  "status": 503,
			  "detail": "The service is temporarily unavailable. Try again later.",
			  "instance": "/api/v1/class-groups/11/assignments",
			  "code": "SERVICE_UNAVAILABLE",
			  "timestamp": "2026-12-07T18:00:25Z",
			  "errorId": "f47ac10b-58cc-4372-a567-0e02b2c3d479"
			}
			""";

	private static final String INTERNAL_ERROR_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Internal Server Error",
			  "status": 500,
			  "detail": "An unexpected error occurred.",
			  "instance": "/api/v1/class-groups/11/assignments",
			  "code": "INTERNAL_ERROR",
			  "timestamp": "2026-12-07T18:00:30Z",
			  "errorId": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d"
			}
			""";

	private final TeachingAssignmentService assignmentService;

	public TeachingAssignmentController(TeachingAssignmentService assignmentService) {
		this.assignmentService = assignmentService;
	}

	@PostMapping("/class-groups/{groupId}/assignments")
	@Operation(summary = "Assign a teacher to a class group",
			description = "Creates a DRAFT assignment. Rules: the teacher is active and has at least the course's "
					+ "minimum degree, the teacher has no other non-cancelled assignment in the group, the "
					+ "non-cancelled shares of the group sum to at most 100 and the offering is not CLOSED.")
	@ApiResponses({
			@ApiResponse(responseCode = "201", description = "Assignment created. The Location header points to it",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = AssignmentItem.class),
							examples = @ExampleObject(value = ASSIGNMENT_EXAMPLE))),
			@ApiResponse(responseCode = "400",
					description = "Invalid body or the teacher does not exist (VALIDATION_ERROR, with errors[])",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = VALIDATION_ERROR_EXAMPLE))),
			@ApiResponse(responseCode = "404", description = "No class group with this id (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = GROUP_NOT_FOUND_EXAMPLE))),
			@ApiResponse(responseCode = "409",
					description = "Shares above 100%, inactive teacher, degree too low, teacher already assigned "
							+ "in the group or the offering is closed (CONFLICT)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = {
									@ExampleObject(name = "Shares above 100%", value = SHARE_LIMIT_CONFLICT_EXAMPLE),
									@ExampleObject(name = "Degree too low", value = DEGREE_CONFLICT_EXAMPLE),
									@ExampleObject(name = "Inactive teacher", value = INACTIVE_TEACHER_CONFLICT_EXAMPLE),
									@ExampleObject(name = "Teacher already assigned", value = DUPLICATE_CONFLICT_EXAMPLE),
									@ExampleObject(name = "Offering closed", value = CLOSED_OFFERING_CONFLICT_EXAMPLE)
							})),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = SERVICE_UNAVAILABLE_EXAMPLE))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = INTERNAL_ERROR_EXAMPLE)))
	})
	public ResponseEntity<AssignmentItem> createAssignment(
			@Parameter(description = "Class group id", example = "11") @PathVariable long groupId,
			@Valid @RequestBody CreateAssignmentRequest request) {
		AssignmentItem created = assignmentService.createAssignment(groupId, request);
		return ResponseEntity
				.created(ServletUriComponentsBuilder.fromCurrentContextPath()
						.path(API_V1)
						.path(ASSIGNMENT_BY_ID_PATH)
						.buildAndExpand(created.id())
						.toUri())
				.body(created);
	}

	@GetMapping(ASSIGNMENT_BY_ID_PATH)
	@Operation(summary = "Get an assignment")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "The assignment",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = AssignmentItem.class),
							examples = @ExampleObject(value = ASSIGNMENT_EXAMPLE))),
			@ApiResponse(responseCode = "404", description = "No assignment with this id (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = ASSIGNMENT_NOT_FOUND_EXAMPLE))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = SERVICE_UNAVAILABLE_EXAMPLE))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = INTERNAL_ERROR_EXAMPLE)))
	})
	public AssignmentItem getAssignment(
			@Parameter(description = "Assignment id", example = "15") @PathVariable long id) {
		return assignmentService.getAssignment(id);
	}

	@PatchMapping(ASSIGNMENT_BY_ID_PATH)
	@Operation(summary = "Change the share of a DRAFT assignment",
			description = "Only DRAFT assignments can be edited. version must match the current version; "
					+ "the new share must keep the group's non-cancelled shares at most 100.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Assignment updated",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = AssignmentItem.class),
							examples = @ExampleObject(value = ASSIGNMENT_EXAMPLE))),
			@ApiResponse(responseCode = "400", description = "Invalid body (VALIDATION_ERROR, with errors[])",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = VALIDATION_ERROR_EXAMPLE))),
			@ApiResponse(responseCode = "404", description = "No assignment with this id (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = ASSIGNMENT_NOT_FOUND_EXAMPLE))),
			@ApiResponse(responseCode = "409",
					description = "Stale version, not DRAFT, shares above 100% or the offering is closed (CONFLICT)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = {
									@ExampleObject(name = "Stale version", value = VERSION_CONFLICT_EXAMPLE),
									@ExampleObject(name = "Not DRAFT", value = NOT_DRAFT_CONFLICT_EXAMPLE),
									@ExampleObject(name = "Shares above 100%", value = SHARE_LIMIT_CONFLICT_EXAMPLE),
									@ExampleObject(name = "Offering closed", value = CLOSED_OFFERING_CONFLICT_EXAMPLE)
							})),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = SERVICE_UNAVAILABLE_EXAMPLE))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = INTERNAL_ERROR_EXAMPLE)))
	})
	public AssignmentItem updateAssignment(
			@Parameter(description = "Assignment id", example = "15") @PathVariable long id,
			@Valid @RequestBody UpdateAssignmentRequest request) {
		return assignmentService.updateAssignment(id, request);
	}

	@PostMapping("/assignments/{id}/cancel")
	@Operation(summary = "Cancel a DRAFT assignment",
			description = "DRAFT -> CANCELLED. A cancelled assignment no longer counts in the share sum, and the "
					+ "same teacher can be assigned to the group again.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Assignment cancelled",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = AssignmentItem.class),
							examples = @ExampleObject(value = ASSIGNMENT_EXAMPLE))),
			@ApiResponse(responseCode = "404", description = "No assignment with this id (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = ASSIGNMENT_NOT_FOUND_EXAMPLE))),
			@ApiResponse(responseCode = "409", description = "Not DRAFT or the offering is closed (CONFLICT)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = {
									@ExampleObject(name = "Not DRAFT", value = NOT_DRAFT_CONFLICT_EXAMPLE),
									@ExampleObject(name = "Offering closed", value = CLOSED_OFFERING_CONFLICT_EXAMPLE)
							})),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = SERVICE_UNAVAILABLE_EXAMPLE))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = INTERNAL_ERROR_EXAMPLE)))
	})
	public AssignmentItem cancelAssignment(
			@Parameter(description = "Assignment id", example = "15") @PathVariable long id) {
		return assignmentService.cancelAssignment(id);
	}

	@PostMapping("/class-groups/{groupId}/assignments/approve")
	@Operation(summary = "Approve the assignments of a class group",
			description = "Moves all DRAFT assignments of the group to APPROVED. Requires the non-cancelled shares "
					+ "to sum to exactly 100 and at least one DRAFT assignment.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "All assignments of the group after approval",
					content = @Content(mediaType = "application/json",
							array = @ArraySchema(schema = @Schema(implementation = AssignmentItem.class)),
							examples = @ExampleObject(value = "[" + ASSIGNMENT_EXAMPLE + "]"))),
			@ApiResponse(responseCode = "404", description = "No class group with this id (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = GROUP_NOT_FOUND_EXAMPLE))),
			@ApiResponse(responseCode = "409",
					description = "Shares do not sum to 100%, no DRAFT assignment to approve or the offering is closed (CONFLICT)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = {
									@ExampleObject(name = "Shares not 100%", value = APPROVAL_SUM_CONFLICT_EXAMPLE),
									@ExampleObject(name = "Nothing to approve", value = NOTHING_TO_APPROVE_CONFLICT_EXAMPLE),
									@ExampleObject(name = "Offering closed", value = CLOSED_OFFERING_CONFLICT_EXAMPLE)
							})),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = SERVICE_UNAVAILABLE_EXAMPLE))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = INTERNAL_ERROR_EXAMPLE)))
	})
	public List<AssignmentItem> approveGroup(
			@Parameter(description = "Class group id", example = "11") @PathVariable long groupId) {
		return assignmentService.approveGroup(groupId);
	}

	@GetMapping("/class-groups/{groupId}/assignments")
	@Operation(summary = "List the assignments of a class group",
			description = "All assignments of the group, CANCELLED included, so the history stays visible.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Assignments of the group",
					content = @Content(mediaType = "application/json",
							array = @ArraySchema(schema = @Schema(implementation = AssignmentItem.class)),
							examples = @ExampleObject(value = "[" + ASSIGNMENT_EXAMPLE + "]"))),
			@ApiResponse(responseCode = "404", description = "No class group with this id (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = GROUP_NOT_FOUND_EXAMPLE))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = SERVICE_UNAVAILABLE_EXAMPLE))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = INTERNAL_ERROR_EXAMPLE)))
	})
	public List<AssignmentItem> getGroupAssignments(
			@Parameter(description = "Class group id", example = "11") @PathVariable long groupId) {
		return assignmentService.getGroupAssignments(groupId);
	}

	@GetMapping("/teachers/{teacherId}/assignments")
	@Operation(summary = "List the assignments of a teacher in a semester",
			description = "DRAFT and APPROVED assignments of the teacher in the semester; CANCELLED ones are left out.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Assignments of the teacher",
					content = @Content(mediaType = "application/json",
							array = @ArraySchema(schema = @Schema(implementation = AssignmentItem.class)),
							examples = @ExampleObject(value = "[" + ASSIGNMENT_EXAMPLE + "]"))),
			@ApiResponse(responseCode = "400", description = "Missing or malformed semesterId (MALFORMED_REQUEST)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = MALFORMED_REQUEST_EXAMPLE))),
			@ApiResponse(responseCode = "404", description = "No teacher or semester with this id (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = TEACHER_OR_SEMESTER_NOT_FOUND_EXAMPLE))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = SERVICE_UNAVAILABLE_EXAMPLE))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = INTERNAL_ERROR_EXAMPLE)))
	})
	public List<AssignmentItem> getTeacherAssignments(
			@Parameter(description = "Teacher id", example = "7") @PathVariable long teacherId,
			@Parameter(description = "Semester id", example = "1", required = true) @RequestParam long semesterId) {
		return assignmentService.getTeacherAssignments(teacherId, semesterId);
	}
}
