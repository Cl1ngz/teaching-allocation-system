package pl.pb.tas.teaching_allocation_system.controllers;

import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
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
import org.springframework.web.bind.annotation.RestController;

import pl.pb.tas.teaching_allocation_system.exceptions.ApiErrorResponse;
import pl.pb.tas.teaching_allocation_system.models.CreateEmploymentRequest;
import pl.pb.tas.teaching_allocation_system.models.EndEmploymentRequest;
import pl.pb.tas.teaching_allocation_system.models.TeacherEmploymentItem;
import pl.pb.tas.teaching_allocation_system.models.UpdateEmploymentRequest;
import pl.pb.tas.teaching_allocation_system.services.EmploymentService;

@RestController
@RequestMapping(EmploymentController.API_V1)
@Tag(name = "Employments", description = "Teacher employment history")
public class EmploymentController {

	static final String API_V1 = "/api/v1";
	private static final String EMPLOYMENT_BY_ID_PATH = "/employments/{id}";

	private final EmploymentService employmentService;

	public EmploymentController(EmploymentService employmentService) {
		this.employmentService = employmentService;
	}

	@GetMapping("/teachers/{teacherId}/employments")
	@Operation(
			summary = "List teacher employments",
			description = "Returns all employments of the teacher ordered from newest to oldest.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Employment list",
					content = @Content(mediaType = "application/json",
							array = @ArraySchema(schema = @Schema(implementation = TeacherEmploymentItem.class)))),
			@ApiResponse(responseCode = "400", description = "Malformed teacher id (MALFORMED_REQUEST)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "Teacher does not exist (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public List<TeacherEmploymentItem> listTeacherEmployments(
			@PathVariable @Parameter(description = "Teacher id.") long teacherId) {
		return employmentService.getTeacherEmployments(teacherId);
	}

	@PostMapping("/teachers/{teacherId}/employments")
	@Operation(
			summary = "Create a teacher employment",
			description = "Registers an employment for the teacher. At most one PRIMARY employment may be active in any overlapping period.")
	@ApiResponses({
			@ApiResponse(responseCode = "201", description = "Employment created. The Location header points to it.",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = TeacherEmploymentItem.class))),
			@ApiResponse(responseCode = "400",
					description = "Invalid body, FTE out of (0, 1], validTo < validFrom, inactive/missing unit, or missing position (VALIDATION_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "Teacher does not exist (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "409", description = "Overlapping PRIMARY employment (CONFLICT)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public ResponseEntity<TeacherEmploymentItem> createEmployment(
			@PathVariable @Parameter(description = "Teacher id.") long teacherId,
			@Valid @RequestBody CreateEmploymentRequest request) {
		TeacherEmploymentItem created = employmentService.createEmployment(teacherId, request);
		return ResponseEntity
				.created(ServletUriComponentsBuilder.fromCurrentContextPath()
						.path(API_V1)
						.path(EMPLOYMENT_BY_ID_PATH)
						.buildAndExpand(created.id())
						.toUri())
				.body(created);
	}
	
	@GetMapping(EMPLOYMENT_BY_ID_PATH)
	@Operation(
			summary = "Employment details",
			description = "Returns a single employment record with unit and position.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Employment details",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = TeacherEmploymentItem.class))),
			@ApiResponse(responseCode = "400", description = "Malformed employment id (MALFORMED_REQUEST)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "Employment does not exist (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public TeacherEmploymentItem getEmployment(
			@PathVariable @Parameter(description = "Employment id.") long id) {
		return employmentService.getEmployment(id);
	}

	@PutMapping(EMPLOYMENT_BY_ID_PATH)
	@Operation(
			summary = "Update an employment",
			description = "Updates unit, position, staff group, employment type, FTE and validity dates.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Employment updated",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = TeacherEmploymentItem.class))),
			@ApiResponse(responseCode = "400",
					description = "Invalid body, FTE out of (0, 1], validTo < validFrom, inactive/missing unit, or missing position (VALIDATION_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "Employment does not exist (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "409", description = "Overlapping PRIMARY employment (CONFLICT)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public TeacherEmploymentItem updateEmployment(
			@PathVariable @Parameter(description = "Employment id.") long id,
			@Valid @RequestBody UpdateEmploymentRequest request) {
		return employmentService.updateEmployment(id, request);
	}

	@PostMapping("/employments/{id}/end")
	@Operation(
			summary = "End an employment",
			description = "Sets validTo on the employment (must be >= validFrom and not overlap another PRIMARY employment).")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Employment ended",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = TeacherEmploymentItem.class))),
			@ApiResponse(responseCode = "400", description = "validTo is missing or before validFrom (VALIDATION_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "Employment does not exist (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "409", description = "Overlapping PRIMARY employment (CONFLICT)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public TeacherEmploymentItem endEmployment(
			@PathVariable @Parameter(description = "Employment id.") long id,
			@Valid @RequestBody EndEmploymentRequest request) {
		return employmentService.endEmployment(id, request);
	}
}
