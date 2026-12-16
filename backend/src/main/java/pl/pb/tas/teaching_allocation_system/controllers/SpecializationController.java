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
import jakarta.validation.constraints.NotNull;

import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import pl.pb.tas.teaching_allocation_system.exceptions.ApiErrorResponse;
import pl.pb.tas.teaching_allocation_system.models.CreateSpecializationRequest;
import pl.pb.tas.teaching_allocation_system.models.SpecializationResponse;
import pl.pb.tas.teaching_allocation_system.models.TeacherSpecializationItem;
import pl.pb.tas.teaching_allocation_system.models.TeacherSpecializationRequest;
import pl.pb.tas.teaching_allocation_system.models.UpdateSpecializationRequest;
import pl.pb.tas.teaching_allocation_system.services.SpecializationService;

@RestController
@RequestMapping("/api/v1")
@Validated
@Tag(name = "Specializations", description = "Teaching specializations and teacher competences")
public class SpecializationController {

	private final SpecializationService specializationService;

	public SpecializationController(SpecializationService specializationService) {
		this.specializationService = specializationService;
	}

	@GetMapping("/specializations")
	@Operation(summary = "List specializations", description = "Returns all specializations sorted by name.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "All specializations",
					content = @Content(mediaType = "application/json",
							array = @ArraySchema(schema = @Schema(implementation = SpecializationResponse.class)))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public List<SpecializationResponse> listSpecializations() {
		return specializationService.getSpecializations();
	}

	@GetMapping("/specializations/{id}")
	@Operation(summary = "Specialization details", description = "Returns a single specialization.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Specialization details",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = SpecializationResponse.class))),
			@ApiResponse(responseCode = "400", description = "Malformed id (MALFORMED_REQUEST)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "Specialization does not exist (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public SpecializationResponse getSpecialization(
			@PathVariable @Parameter(description = "Specialization id.") long id) {
		return specializationService.getSpecialization(id);
	}

	@PostMapping("/specializations")
	@Operation(summary = "Create a specialization", description = "Creates a new specialization with a unique code.")
	@ApiResponses({
			@ApiResponse(responseCode = "201", description = "Specialization created. The Location header points to it.",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = SpecializationResponse.class))),
			@ApiResponse(responseCode = "400", description = "Invalid body (VALIDATION_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "409", description = "Specialization with this code already exists (CONFLICT)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public ResponseEntity<SpecializationResponse> createSpecialization(
			@Valid @RequestBody CreateSpecializationRequest request) {
		SpecializationResponse created = specializationService.createSpecialization(request);
		return ResponseEntity
				.created(ServletUriComponentsBuilder.fromCurrentRequest()
						.path("/{id}")
						.buildAndExpand(created.id())
						.toUri())
				.body(created);
	}

	@PutMapping("/specializations/{id}")
	@Operation(summary = "Update a specialization", description = "Updates specialization code, name and description.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Specialization updated",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = SpecializationResponse.class))),
			@ApiResponse(responseCode = "400", description = "Invalid body or malformed id (VALIDATION_ERROR, MALFORMED_REQUEST)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "Specialization does not exist (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "409", description = "Specialization with this code already exists (CONFLICT)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public SpecializationResponse updateSpecialization(
			@PathVariable @Parameter(description = "Specialization id.") long id,
			@Valid @RequestBody UpdateSpecializationRequest request) {
		return specializationService.updateSpecialization(id, request);
	}

	@GetMapping("/teachers/{teacherId}/specializations")
	@Operation(
			summary = "List teacher specializations",
			description = "Returns all specializations assigned to the teacher.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Teacher specializations",
					content = @Content(mediaType = "application/json",
							array = @ArraySchema(schema = @Schema(implementation = TeacherSpecializationItem.class)))),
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
	public List<TeacherSpecializationItem> getTeacherSpecializations(
			@PathVariable @Parameter(description = "Teacher id.") long teacherId) {
		return specializationService.getTeacherSpecializations(teacherId);
	}

	@PutMapping("/teachers/{teacherId}/specializations")
	@Operation(
			summary = "Replace teacher specializations",
			description = "Replaces the entire set of specializations assigned to the teacher.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Teacher specializations updated",
					content = @Content(mediaType = "application/json",
							array = @ArraySchema(schema = @Schema(implementation = TeacherSpecializationItem.class)))),
			@ApiResponse(responseCode = "400",
					description = "Invalid level (must be 1-3), duplicate specializationId, or missing specialization (VALIDATION_ERROR)",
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
	public List<TeacherSpecializationItem> replaceTeacherSpecializations(
			@PathVariable @Parameter(description = "Teacher id.") long teacherId,
			@RequestBody @NotNull List<@NotNull @Valid TeacherSpecializationRequest> items) {
		return specializationService.replaceTeacherSpecializations(teacherId, items);
	}
}
