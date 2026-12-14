package pl.pb.tas.teaching_allocation_system.controllers;

import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import pl.pb.tas.teaching_allocation_system.exceptions.ApiErrorResponse;
import pl.pb.tas.teaching_allocation_system.models.CreateStudyProgramRequest;
import pl.pb.tas.teaching_allocation_system.models.PageResponse;
import pl.pb.tas.teaching_allocation_system.models.StudyProgramCoursesResponse;
import pl.pb.tas.teaching_allocation_system.models.StudyProgramDetail;
import pl.pb.tas.teaching_allocation_system.models.StudyProgramListItem;
import pl.pb.tas.teaching_allocation_system.models.UpdateStudyProgramCoursesRequest;
import pl.pb.tas.teaching_allocation_system.models.UpdateStudyProgramRequest;
import pl.pb.tas.teaching_allocation_system.services.StudyProgramService;

@RestController
@RequestMapping("/api/v1")
@Validated
@Tag(name = "Study programs", description = "Study programs run by organizational units and their course plans")
public class StudyProgramController {

	private final StudyProgramService studyProgramService;

	public StudyProgramController(StudyProgramService studyProgramService) {
		this.studyProgramService = studyProgramService;
	}

	@GetMapping("/study-programs")
	@Operation(summary = "List study programs",
			description = "Paginated study program catalogue with optional unit, active and search filters.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Paginated study program list",
					useReturnTypeSchema = true,
					content = @Content(mediaType = "application/json")),
			@ApiResponse(responseCode = "400",
					description = "Invalid pagination/sorting/filter parameter or malformed request (VALIDATION_ERROR, MALFORMED_REQUEST)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public ResponseEntity<PageResponse<StudyProgramListItem>> listStudyPrograms(
			@Parameter(description = "Only study programs of this unit.")
			@RequestParam(required = false) Long unitId,
			@Parameter(description = "Filter by the active flag.")
			@RequestParam(required = false) Boolean active,
			@Parameter(description = "Case-insensitive search over code and name.")
			@RequestParam(required = false) String q,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(required = false) @Min(1) @Max(100) Integer size,
			@Parameter(description = "Sort fields: id, code, name, level, usosId, active, unitName. "
					+ "Format: field or field:asc|desc; several fields: repeat the parameter or separate them with commas.", example = "name:asc")
			@RequestParam(required = false) String[] sort) {
		return ResponseEntity.ok(studyProgramService.getStudyPrograms(unitId, active, q, page, size, sort));
	}

	@GetMapping("/study-programs/{id}")
	@Operation(summary = "Study program details",
			description = "One study program with its unit.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Study program details",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = StudyProgramDetail.class))),
			@ApiResponse(responseCode = "400", description = "Malformed id (MALFORMED_REQUEST)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "No study program with this id (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = """
									{
									  "type": "about:blank",
									  "title": "Not Found",
									  "status": 404,
									  "detail": "Study program not found.",
									  "instance": "/api/v1/study-programs/7",
									  "code": "NOT_FOUND",
									  "timestamp": "2026-12-02T10:00:00Z",
									  "errorId": "3f2504e0-4f89-11d3-9a0c-0305e82c3301"
									}
									""")))
	})
	public StudyProgramDetail getStudyProgram(@PathVariable @Parameter(description = "Study program id.") long id) {
		return studyProgramService.getStudyProgram(id);
	}

	@PostMapping("/study-programs")
	@Operation(summary = "Create a study program",
			description = "Creates a study program. The program is always created active.")
	@ApiResponses({
			@ApiResponse(responseCode = "201", description = "Study program created. The Location header points to it",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = StudyProgramDetail.class))),
			@ApiResponse(responseCode = "400",
					description = "Invalid body, or the referenced unit does not exist or is inactive (VALIDATION_ERROR, with errors[])",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "409", description = "Study program with this code or USOS id already exists (CONFLICT)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
					examples = @ExampleObject(value = """
							{
							  "type": "about:blank",
							  "title": "Conflict",
							  "status": 409,
							  "detail": "Study program with this code already exists.",
							  "instance": "/api/v1/study-programs",
							  "code": "CONFLICT",
							  "timestamp": "2026-12-02T10:00:00Z",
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
	public ResponseEntity<StudyProgramDetail> createStudyProgram(
			@Valid @RequestBody CreateStudyProgramRequest request) {
		StudyProgramDetail created = studyProgramService.createStudyProgram(request);
		return ResponseEntity
				.created(ServletUriComponentsBuilder.fromCurrentRequest()
						.path("/{id}")
						.buildAndExpand(created.id())
						.toUri())
				.body(created);
	}

	@PutMapping("/study-programs/{id}")
	@Operation(summary = "Update a study program",
			description = "Full replace of the study program fields.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Study program updated",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = StudyProgramDetail.class))),
			@ApiResponse(responseCode = "400",
					description = "Invalid body, or the referenced unit does not exist or is inactive (VALIDATION_ERROR, with errors[]), or malformed id (MALFORMED_REQUEST)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404",
					description = "No study program with this id exists (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "409", description = "Stale version, or study program with this code/USOS id already exists (CONFLICT)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
					examples = @ExampleObject(value = """
							{
							  "type": "about:blank",
							  "title": "Conflict",
							  "status": 409,
							  "detail": "The study program was changed by someone else. Reload it and try again.",
							  "instance": "/api/v1/study-programs/7",
							  "code": "CONFLICT",
							  "timestamp": "2026-12-02T10:00:00Z",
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
	public StudyProgramDetail updateStudyProgram(
			@PathVariable @Parameter(description = "Study program id.") long id,
			@Valid @RequestBody UpdateStudyProgramRequest request) {
		return studyProgramService.updateStudyProgram(id, request);
	}

	@PostMapping("/study-programs/{id}/deactivate")
	@Operation(summary = "Deactivate a study program", description = "Hides the study program from planning. Not idempotent: deactivating an inactive study program returns 409 CONFLICT.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Study program deactivated, the response carries the new version",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = StudyProgramDetail.class))),
			@ApiResponse(responseCode = "400", description = "Malformed id (MALFORMED_REQUEST)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "No study program with this id (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "409", description = "Study program is already inactive (CONFLICT)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public StudyProgramDetail deactivateStudyProgram(
			@PathVariable @Parameter(description = "Study program id.") long id) {
		return studyProgramService.setActive(id, false);
	}

	@PostMapping("/study-programs/{id}/activate")
	@Operation(summary = "Activate a study program", description = "Makes the study program visible to planning. Not idempotent: activating an active study program returns 409 CONFLICT.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Study program activated, the response carries the new version",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = StudyProgramDetail.class))),
			@ApiResponse(responseCode = "400", description = "Malformed id (MALFORMED_REQUEST)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "No study program with this id (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "409", description = "Study program is already active (CONFLICT)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public StudyProgramDetail activateStudyProgram(
			@PathVariable @Parameter(description = "Study program id.") long id) {
		return studyProgramService.setActive(id, true);
	}

	@GetMapping("/study-programs/{id}/courses")
	@Operation(summary = "Study program course plan",
			description = "Courses of the study program ordered by semester, each with its semester "
					+ "number and the mandatory flag. The response carries the study program version "
					+ "the client sends back when replacing the plan.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Course plan with the study program version",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = StudyProgramCoursesResponse.class))),
			@ApiResponse(responseCode = "400", description = "Malformed id (MALFORMED_REQUEST)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "No study program with this id (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public StudyProgramCoursesResponse getProgramCourses(
			@PathVariable @Parameter(description = "Study program id.") long id) {
		return studyProgramService.getProgramCourses(id);
	}

	@PutMapping("/study-programs/{id}/courses")
	@Operation(summary = "Replace the study program course plan",
			description = "Full replace of the course plan. Each item is one course with its semester "
					+ "number (1-12) and the mandatory flag; a course may appear at most once per "
					+ "study program, but the same course may be planned in other programs in a "
					+ "different semester. Replacing the plan is treated as a change of the study "
					+ "program itself: a stale version is rejected with 409 CONFLICT and the "
					+ "replacement bumps the version.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Course plan replaced; the response carries the new version",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = StudyProgramCoursesResponse.class))),
			@ApiResponse(responseCode = "400",
					description = "Invalid body, semesterNo outside 1-12, a duplicated course in the list, "
							+ "or a referenced course does not exist or is inactive "
							+ "(VALIDATION_ERROR, with errors[]), or malformed id (MALFORMED_REQUEST)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "No study program with this id (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "409", description = "Stale study program version (CONFLICT)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
					examples = @ExampleObject(value = """
							{
							  "type": "about:blank",
							  "title": "Conflict",
							  "status": 409,
							  "detail": "The study program was changed by someone else. Reload it and try again.",
							  "instance": "/api/v1/study-programs/7/courses",
							  "code": "CONFLICT",
							  "timestamp": "2026-12-02T10:00:00Z",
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
	public StudyProgramCoursesResponse replaceProgramCourses(
			@PathVariable @Parameter(description = "Study program id.") long id,
			@Valid @RequestBody UpdateStudyProgramCoursesRequest request) {
		return studyProgramService.replaceProgramCourses(id, request);
	}
}
