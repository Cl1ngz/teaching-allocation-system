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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import pl.pb.tas.teaching_allocation_system.exceptions.ApiErrorResponse;
import pl.pb.tas.teaching_allocation_system.models.CreateTeacherDutyRequest;
import pl.pb.tas.teaching_allocation_system.models.TeacherDutyResponse;
import pl.pb.tas.teaching_allocation_system.models.UpdateTeacherDutyRequest;
import pl.pb.tas.teaching_allocation_system.services.TeacherDutyService;

@RestController
@RequestMapping(ApiPaths.V1)
@Tag(name = "Teacher Duties", description = "Additional duties and pensum reductions")
public class TeacherDutyController {

	private static final String TEACHER_DUTIES_PATH = "/teacher-duties";

	private final TeacherDutyService teacherDutyService;

	public TeacherDutyController(TeacherDutyService teacherDutyService) {
		this.teacherDutyService = teacherDutyService;
	}

	@GetMapping("/teachers/{teacherId}/duties")
	@Operation(
			summary = "List teacher duties",
			description = "Returns additional duties of the teacher, optionally filtered by academicYearId.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Teacher duty list",
					content = @Content(mediaType = "application/json",
							array = @ArraySchema(schema = @Schema(implementation = TeacherDutyResponse.class)))),
			@ApiResponse(responseCode = "400", description = "Malformed parameter (MALFORMED_REQUEST)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "Teacher or academic year does not exist (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public List<TeacherDutyResponse> listTeacherDuties(
			@PathVariable @Parameter(description = "Teacher id.") long teacherId,
			@RequestParam(required = false) @Parameter(description = "Optional academic year id filter.") Long academicYearId) {
		return teacherDutyService.getTeacherDuties(teacherId, academicYearId);
	}

	@PostMapping("/teachers/{teacherId}/duties")
	@Operation(
			summary = "Add a teacher duty",
			description = "Assigns an additional duty to a teacher, defaulting reductionHours from the duty type, and recalculates pensum.")
	@ApiResponses({
			@ApiResponse(responseCode = "201", description = "Duty created. The Location header points to it.",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = TeacherDutyResponse.class))),
			@ApiResponse(responseCode = "400",
					description = "Invalid body, negative reductionHours, or missing academic year / duty type (VALIDATION_ERROR)",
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
	public ResponseEntity<TeacherDutyResponse> createDuty(
			@PathVariable @Parameter(description = "Teacher id.") long teacherId,
			@Valid @RequestBody CreateTeacherDutyRequest request) {
		TeacherDutyResponse created = teacherDutyService.createDuty(teacherId, request);
		return ResponseEntity
				.created(ServletUriComponentsBuilder.fromCurrentContextPath()
						.path(ApiPaths.V1)
						.path(TEACHER_DUTIES_PATH)
						.path("/{id}")
						.buildAndExpand(created.id())
						.toUri())
				.body(created);
	}

	@GetMapping(TEACHER_DUTIES_PATH + "/{id}")
	@Operation(summary = "Teacher duty details", description = "Returns a single teacher duty record.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Teacher duty details",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = TeacherDutyResponse.class))),
			@ApiResponse(responseCode = "400", description = "Malformed id (MALFORMED_REQUEST)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "Teacher duty does not exist (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public TeacherDutyResponse getDuty(@PathVariable @Parameter(description = "Teacher duty id.") long id) {
		return teacherDutyService.getDuty(id);
	}

	@PutMapping(TEACHER_DUTIES_PATH + "/{id}")
	@Operation(
			summary = "Update a teacher duty",
			description = "Updates the duty and recalculates the teacher's pensum for the affected academic year(s).")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Teacher duty updated",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = TeacherDutyResponse.class))),
			@ApiResponse(responseCode = "400",
					description = "Invalid body, negative reductionHours, or missing academic year / duty type (VALIDATION_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "Teacher duty does not exist (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public TeacherDutyResponse updateDuty(
			@PathVariable @Parameter(description = "Teacher duty id.") long id,
			@Valid @RequestBody UpdateTeacherDutyRequest request) {
		return teacherDutyService.updateDuty(id, request);
	}

	@DeleteMapping(TEACHER_DUTIES_PATH + "/{id}")
	@Operation(
			summary = "Delete a teacher duty",
			description = "Deletes the duty and recalculates the teacher's pensum for that academic year.")
	@ApiResponses({
			@ApiResponse(responseCode = "204", description = "Teacher duty deleted"),
			@ApiResponse(responseCode = "400", description = "Malformed id (MALFORMED_REQUEST)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "Teacher duty does not exist (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public ResponseEntity<Void> deleteDuty(@PathVariable @Parameter(description = "Teacher duty id.") long id) {
		teacherDutyService.deleteDuty(id);
		return ResponseEntity.noContent().build();
	}
}
