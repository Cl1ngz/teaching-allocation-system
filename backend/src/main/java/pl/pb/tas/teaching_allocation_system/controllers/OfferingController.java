package pl.pb.tas.teaching_allocation_system.controllers;

import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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
import pl.pb.tas.teaching_allocation_system.models.CreateOfferingRequest;
import pl.pb.tas.teaching_allocation_system.models.OfferingListItem;
import pl.pb.tas.teaching_allocation_system.models.UpdateOfferingStatusRequest;
import pl.pb.tas.teaching_allocation_system.models.enums.OfferingStatus;
import pl.pb.tas.teaching_allocation_system.services.OfferingService;

@RestController
@RequestMapping(OfferingController.API_V1)
@Validated
@Tag(name = "Course offerings", description = "Courses offered in a semester")
public class OfferingController {

	static final String API_V1 = "/api/v1";
	private static final String OFFERING_BY_ID_PATH = "/offerings/{id}";

	private static final String OFFERING_EXAMPLE = """
			{
			  "id": 3,
			  "semesterId": 1,
			  "courseId": 7,
			  "courseCode": "INF-101",
			  "courseName": "Algorytmy i struktury danych",
			  "status": "PLANNED",
			  "groupCount": 0,
			  "fullyAssignedGroupCount": 0,
			  "assignedHours": 0.00,
			  "totalHours": 0.00,
			  "version": 0
			}
			""";

	private final OfferingService offeringService;

	public OfferingController(OfferingService offeringService) {
		this.offeringService = offeringService;
	}

	@PostMapping("/semesters/{semesterId}/offerings")
	@Operation(summary = "Offer a course in a semester",
			description = "Creates an offering of the course with the PLANNED status. A course can be "
					+ "offered in many semesters, but only once in each of them.")
	@ApiResponses({
			@ApiResponse(responseCode = "201", description = "Offering created. The Location header points to it",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = OfferingListItem.class),
							examples = @ExampleObject(value = OFFERING_EXAMPLE))),
			@ApiResponse(responseCode = "400",
					description = "Invalid body or the course does not exist or is inactive (VALIDATION_ERROR, with errors[])",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "No semester with this id (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "409", description = "The course is already offered in this semester (CONFLICT)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = """
									{
									  "type": "about:blank",
									  "title": "Conflict",
									  "status": 409,
									  "detail": "The course is already offered in this semester.",
									  "instance": "/api/v1/semesters/1/offerings",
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
	public ResponseEntity<OfferingListItem> createOffering(
			@Parameter(description = "Semester the course is offered in.") @PathVariable long semesterId,
			@Valid @RequestBody CreateOfferingRequest request) {
		OfferingListItem created = offeringService.createOffering(semesterId, request);
		return ResponseEntity
				.created(ServletUriComponentsBuilder.fromCurrentContextPath()
						.path(API_V1)
						.path(OFFERING_BY_ID_PATH)
						.buildAndExpand(created.id())
						.toUri())
				.body(created);
	}

	@GetMapping("/semesters/{semesterId}/offerings")
	@Operation(summary = "List offerings of a semester",
			description = "All offerings of the semester with the course name, group count and assignment "
					+ "cover. Assignments with the CANCELLED status are ignored. No pagination: a semester "
					+ "offers a limited number of courses.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Offerings with their assignment cover",
					content = @Content(mediaType = "application/json",
							array = @ArraySchema(schema = @Schema(implementation = OfferingListItem.class)),
							examples = @ExampleObject(value = "[" + OFFERING_EXAMPLE + "]"))),
			@ApiResponse(responseCode = "404", description = "No semester with this id (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public List<OfferingListItem> getOfferings(
			@Parameter(description = "Semester whose offerings are listed.") @PathVariable long semesterId,
			@Parameter(description = "Only courses of this unit.") @RequestParam(required = false) Long unitId,
			@Parameter(description = "Filter by the offering status.") @RequestParam(required = false)
			OfferingStatus status) {
		return offeringService.getOfferings(semesterId, unitId, status);
	}

	@GetMapping(OFFERING_BY_ID_PATH)
	@Operation(summary = "Offering details",
			description = "One offering with the course and its assignment cover, the same data as one "
					+ "item of the semester list. CANCELLED assignments are ignored.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "The offering with its assignment cover",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = OfferingListItem.class),
							examples = @ExampleObject(value = OFFERING_EXAMPLE))),
			@ApiResponse(responseCode = "400", description = "Malformed id (MALFORMED_REQUEST)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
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
	public OfferingListItem getOffering(@Parameter(description = "Offering id.") @PathVariable long id) {
		return offeringService.getOffering(id);
	}

	@PatchMapping(OFFERING_BY_ID_PATH)
	@Operation(summary = "Change the offering status",
			description = "Moves the status one step: PLANNED <-> OPEN <-> CLOSED. The same status and "
					+ "jumps over a step are rejected.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Status changed, the response carries the new version",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = OfferingListItem.class),
							examples = @ExampleObject(value = OFFERING_EXAMPLE))),
			@ApiResponse(responseCode = "400", description = "Invalid body (VALIDATION_ERROR, with errors[])",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "No offering with this id (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "409",
					description = "The offering already has this status or the change skips a step (CONFLICT)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public OfferingListItem updateOfferingStatus(
			@Parameter(description = "Offering id.") @PathVariable long id,
			@Valid @RequestBody UpdateOfferingStatusRequest request) {
		return offeringService.updateStatus(id, request);
	}
}
