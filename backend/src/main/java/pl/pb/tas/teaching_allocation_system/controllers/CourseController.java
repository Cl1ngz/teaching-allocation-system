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
import pl.pb.tas.teaching_allocation_system.models.CourseDetail;
import pl.pb.tas.teaching_allocation_system.models.CourseListItem;
import pl.pb.tas.teaching_allocation_system.models.CreateCourseRequest;
import pl.pb.tas.teaching_allocation_system.models.PageResponse;
import pl.pb.tas.teaching_allocation_system.models.UpdateCourseRequest;
import pl.pb.tas.teaching_allocation_system.services.CourseService;

@RestController
@RequestMapping("/api/v1")
@Validated
@Tag(name = "Courses", description = "Course catalogue")
public class CourseController {

	private final CourseService courseService;

	public CourseController(CourseService courseService) {
		this.courseService = courseService;
	}

	@GetMapping("/courses")
	@Operation(summary = "List courses",
			description = "Paginated course catalogue with optional unit, study program, active and search filters.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Paginated course list",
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
	public ResponseEntity<PageResponse<CourseListItem>> listCourses(
			@Parameter(description = "Only courses of this unit.")
			@RequestParam(required = false) Long unitId,
			@Parameter(description = "Only courses planned in this study program.")
			@RequestParam(required = false) Long studyProgramId,
			@Parameter(description = "Filter by the active flag.")
			@RequestParam(required = false) Boolean active,
			@Parameter(description = "Case-insensitive search over code, name and English name.")
			@RequestParam(required = false) String q,
			@RequestParam(defaultValue = "0") @Min(0) int page,
			@RequestParam(required = false) @Min(1) @Max(100) Integer size,
			@Parameter(description = "Sort fields: id, code, name, nameEn, ects, active, unitName. "
					+ "Format: field or field:asc|desc; several fields: repeat the parameter or separate them with commas.", example = "name:asc")
			@RequestParam(required = false) String[] sort) {
		return ResponseEntity.ok(courseService.getCourses(unitId, studyProgramId, active, q, page, size, sort));
	}

	@GetMapping("/courses/{id}")
	@Operation(summary = "Course details",
			description = "One course with its unit, minimum degree and planned class hours.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Course details",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = CourseDetail.class))),
			@ApiResponse(responseCode = "400", description = "Malformed id (MALFORMED_REQUEST)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "No course with this id (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = """
									{
									  "type": "about:blank",
									  "title": "Not Found",
									  "status": 404,
									  "detail": "Course not found.",
									  "instance": "/api/v1/courses/7",
									  "code": "NOT_FOUND",
									  "timestamp": "2026-12-02T10:00:00Z",
									  "errorId": "3f2504e0-4f89-11d3-9a0c-0305e82c3301"
									}
									""")))
	})
	public CourseDetail getCourse(@PathVariable @Parameter(description = "Course id.") long id) {
		return courseService.getCourse(id);
	}

	@PostMapping("/courses")
	@Operation(summary = "Create a course",
			description = "Creates a course")
	@ApiResponses({
			@ApiResponse(responseCode = "201", description = "Course created. The Location header points to it",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = CourseDetail.class))),
			@ApiResponse(responseCode = "400",
					description = "Invalid body, or a referenced unit, degree or class type does not exist or is inactive (VALIDATION_ERROR, with errors[])",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "409", description = "Course with this code or USOS id already exists (CONFLICT)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = """
									{
									  "type": "about:blank",
									  "title": "Conflict",
									  "status": 409,
									  "detail": "Course with this code already exists.",
									  "instance": "/api/v1/courses",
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
	public ResponseEntity<CourseDetail> createCourse(@Valid @RequestBody CreateCourseRequest request) {
		CourseDetail created = courseService.createCourse(request);
		return ResponseEntity
				.created(ServletUriComponentsBuilder.fromCurrentRequest()
						.path("/{id}")
						.buildAndExpand(created.id())
						.toUri())
				.body(created);
	}

	@PutMapping("/courses/{id}")
	@Operation(summary = "Update a course",
			description = "Full replace of the course fields and planned class hours.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Course updated",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = CourseDetail.class))),
			@ApiResponse(responseCode = "400",
					description = "Invalid body, or a referenced unit, degree or class type does not exist or is inactive (VALIDATION_ERROR, with errors[]), or malformed id (MALFORMED_REQUEST)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404",
					description = "No course with this id exists (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "409", description = "Stale version, course with this code/USOS id already exists, or a removed class type is still used by groups (CONFLICT)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = """
									{
									  "type": "about:blank",
									  "title": "Conflict",
									  "status": 409,
									  "detail": "The course was changed by someone else. Reload it and try again.",
									  "instance": "/api/v1/courses/7",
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
	public CourseDetail updateCourse(
			@PathVariable @Parameter(description = "Course id.") long id,
			@Valid @RequestBody UpdateCourseRequest request) {
		return courseService.updateCourse(id, request);
	}

	@PostMapping("/courses/{id}/deactivate")
	@Operation(summary = "Deactivate a course", description = "Hides the course from planning. Not idempotent: deactivating an inactive course returns 409 CONFLICT.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Course deactivated, the response carries the new version",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = CourseDetail.class))),
			@ApiResponse(responseCode = "400", description = "Malformed id (MALFORMED_REQUEST)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "No course with this id (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "409", description = "Course is already inactive (CONFLICT)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public CourseDetail deactivateCourse(@PathVariable @Parameter(description = "Course id.") long id) {
		return courseService.setActive(id, false);
	}

	@PostMapping("/courses/{id}/activate")
	@Operation(summary = "Activate a course", description = "Makes the course visible to planning. Not idempotent: activating an active course returns 409 CONFLICT.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Course activated, the response carries the new version",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = CourseDetail.class))),
			@ApiResponse(responseCode = "400", description = "Malformed id (MALFORMED_REQUEST)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "404", description = "No course with this id (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "409", description = "Course is already active (CONFLICT)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class)))
	})
	public CourseDetail activateCourse(@PathVariable @Parameter(description = "Course id.") long id) {
		return courseService.setActive(id, true);
	}
}
