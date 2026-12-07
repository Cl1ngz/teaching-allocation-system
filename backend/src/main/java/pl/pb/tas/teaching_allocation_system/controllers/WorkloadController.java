package pl.pb.tas.teaching_allocation_system.controllers;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import pl.pb.tas.teaching_allocation_system.exceptions.ApiErrorResponse;
import pl.pb.tas.teaching_allocation_system.models.PageResponse;
import pl.pb.tas.teaching_allocation_system.models.TeacherWorkloadListItem;
import pl.pb.tas.teaching_allocation_system.models.TeacherWorkloadResponse;
import pl.pb.tas.teaching_allocation_system.models.enums.WorkloadStatus;
import pl.pb.tas.teaching_allocation_system.models.enums.WorkloadVariant;
import pl.pb.tas.teaching_allocation_system.services.WorkloadService;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Workload", description = "Teaching workload of teachers compared with their effective pensum")
public class WorkloadController {

	private static final String TEACHER_WORKLOAD_EXAMPLE = """
			{
			  "teacherId": 7,
			  "firstName": "Jan",
			  "lastName": "Kowalski",
			  "active": true,
			  "unitId": 3,
			  "unitName": "Katedra Oprogramowania",
			  "academicYearId": 1,
			  "academicYearLabel": "2026/2027",
			  "effectivePensumHours": 240.00,
			  "pensumCalculatedAt": "2026-12-07T17:00:00Z",
			  "approved": {
			    "hours": { "winter": 30.00, "summer": 15.00, "year": 45.00 },
			    "weightedHours": { "winter": 37.50, "summer": 15.00, "year": 52.50 },
			    "difference": -187.50,
			    "status": "UNDER"
			  },
			  "planned": {
			    "hours": { "winter": 30.00, "summer": 15.00, "year": 45.00 },
			    "weightedHours": { "winter": 37.50, "summer": 15.00, "year": 52.50 },
			    "difference": -187.50,
			    "status": "UNDER"
			  },
			  "assignments": [
			    {
			      "assignmentId": 15,
			      "classGroupId": 11,
			      "term": "WINTER",
			      "courseCode": "INF-BD",
			      "courseName": "Bazy danych",
			      "classTypeCode": "LECTURE",
			      "hourWeight": 1.50,
			      "groupCode": "W1",
			      "groupHours": 30.00,
			      "sharePercent": 50.00,
			      "hours": 15.00,
			      "weightedHours": 22.50,
			      "status": "APPROVED"
			    }
			  ]
			}
			""";

	private static final String WORKLOAD_LIST_EXAMPLE = """
			{
			  "content": [
			    {
			      "teacherId": 7,
			      "firstName": "Jan",
			      "lastName": "Kowalski",
			      "active": true,
			      "unitId": 3,
			      "unitName": "Katedra Oprogramowania",
			      "effectivePensumHours": 240.00,
			      "pensumCalculatedAt": "2026-12-07T17:00:00Z",
			      "approved": {
			        "hours": { "winter": 30.00, "summer": 15.00, "year": 45.00 },
			        "weightedHours": { "winter": 37.50, "summer": 15.00, "year": 52.50 },
			        "difference": -187.50,
			        "status": "UNDER"
			      },
			      "planned": {
			        "hours": { "winter": 30.00, "summer": 15.00, "year": 45.00 },
			        "weightedHours": { "winter": 37.50, "summer": 15.00, "year": 52.50 },
			        "difference": -187.50,
			        "status": "UNDER"
			      }
			    }
			  ],
			  "page": 0,
			  "size": 20,
			  "totalElements": 1,
			  "totalPages": 1
			}
			""";

	private static final String MALFORMED_REQUEST_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Bad Request",
			  "status": 400,
			  "detail": "The request is malformed or unreadable.",
			  "instance": "/api/v1/academic-years/1/workloads",
			  "code": "MALFORMED_REQUEST",
			  "timestamp": "2026-12-07T18:00:05Z",
			  "errorId": "6f9619ff-8b86-d011-b42d-00cf4fc964ff"
			}
			""";

	private static final String PAGING_VALIDATION_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Bad Request",
			  "status": 400,
			  "detail": "Request validation failed.",
			  "instance": "/api/v1/academic-years/1/workloads",
			  "code": "VALIDATION_ERROR",
			  "timestamp": "2026-12-07T18:00:00Z",
			  "errorId": "550e8400-e29b-41d4-a716-446655440000",
			  "errors": [
			    {
			      "field": "size",
			      "code": "Range",
			      "message": "size must be between 1 and 100"
			    }
			  ]
			}
			""";

	private static final String TEACHER_NOT_FOUND_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Not Found",
			  "status": 404,
			  "detail": "Teacher 99 does not exist.",
			  "instance": "/api/v1/teachers/99/workload",
			  "code": "NOT_FOUND",
			  "timestamp": "2026-12-07T18:00:10Z",
			  "errorId": "3f2504e0-4f89-11d3-9a0c-0305e82c3301"
			}
			""";

	private static final String YEAR_NOT_FOUND_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Not Found",
			  "status": 404,
			  "detail": "Academic year 99 does not exist.",
			  "instance": "/api/v1/academic-years/99/workloads",
			  "code": "NOT_FOUND",
			  "timestamp": "2026-12-07T18:00:10Z",
			  "errorId": "3f2504e0-4f89-11d3-9a0c-0305e82c3301"
			}
			""";

	private static final String SERVICE_UNAVAILABLE_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Service Unavailable",
			  "status": 503,
			  "detail": "The service is temporarily unavailable. Try again later.",
			  "instance": "/api/v1/academic-years/1/workloads",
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
			  "instance": "/api/v1/academic-years/1/workloads",
			  "code": "INTERNAL_ERROR",
			  "timestamp": "2026-12-07T18:00:30Z",
			  "errorId": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d"
			}
			""";

	private final WorkloadService workloadService;

	public WorkloadController(WorkloadService workloadService) {
		this.workloadService = workloadService;
	}

	@GetMapping("/teachers/{teacherId}/workload")
	@Operation(summary = "Workload of a teacher in an academic year",
			description = "Non-cancelled assignments in the semesters of the year. hours = group hours x share / 100, "
					+ "weighted hours = hours x class type weight. Sums per winter, summer and year in two variants: "
					+ "approved (APPROVED) and planned (DRAFT + APPROVED). The status compares weighted yearly hours "
					+ "with the effective pensum (SF-40): MET within 0.01 h, NO_PENSUM without a snapshot.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Workload with the assignments it comes from",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = TeacherWorkloadResponse.class),
							examples = @ExampleObject(value = TEACHER_WORKLOAD_EXAMPLE))),
			@ApiResponse(responseCode = "400", description = "Missing or malformed academicYearId (MALFORMED_REQUEST)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = MALFORMED_REQUEST_EXAMPLE))),
			@ApiResponse(responseCode = "404", description = "Teacher or academic year not found (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = {
									@ExampleObject(name = "Teacher not found", value = TEACHER_NOT_FOUND_EXAMPLE),
									@ExampleObject(name = "Academic year not found", value = YEAR_NOT_FOUND_EXAMPLE)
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
	public TeacherWorkloadResponse getTeacherWorkload(
			@Parameter(description = "Teacher id", example = "7") @PathVariable long teacherId,
			@Parameter(description = "Academic year id", example = "1", required = true) @RequestParam long academicYearId) {
		return workloadService.getTeacherWorkload(teacherId, academicYearId);
	}

	@GetMapping("/academic-years/{academicYearId}/workloads")
	@Operation(summary = "Workload list of an academic year",
			description = "Active teachers, plus inactive ones with non-cancelled assignments in the year, with the sums "
					+ "and statuses of both variants. Unit = current PRIMARY employment. status filters by the status "
					+ "of the given variant (PLANNED by default), e.g. status=OVER for the over-pensum alert. "
					+ "Fixed order: last name, first name, id. One aggregating query, no query per teacher.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "One page of the workload list",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = PageResponse.class),
							examples = @ExampleObject(value = WORKLOAD_LIST_EXAMPLE))),
			@ApiResponse(responseCode = "400",
					description = "Unknown status or variant, malformed parameter (MALFORMED_REQUEST), "
							+ "page or size out of range (VALIDATION_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = {
									@ExampleObject(name = "Unknown status or variant", value = MALFORMED_REQUEST_EXAMPLE),
									@ExampleObject(name = "Size out of range", value = PAGING_VALIDATION_EXAMPLE)
							})),
			@ApiResponse(responseCode = "404", description = "Academic year not found (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = YEAR_NOT_FOUND_EXAMPLE))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = SERVICE_UNAVAILABLE_EXAMPLE))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = INTERNAL_ERROR_EXAMPLE)))
	})
	public PageResponse<TeacherWorkloadListItem> getYearWorkloads(
			@Parameter(description = "Academic year id", example = "1") @PathVariable long academicYearId,
			@Parameter(description = "Only teachers whose current PRIMARY employment is in this unit.", example = "3")
			@RequestParam(required = false) Long unitId,
			@Parameter(description = "Only teachers with this status in the chosen variant.", example = "OVER")
			@RequestParam(required = false) WorkloadStatus status,
			@Parameter(description = "Variant the status filter uses; PLANNED by default.", example = "PLANNED")
			@RequestParam(required = false) WorkloadVariant variant,
			@Parameter(description = "Page number, from 0.", example = "0")
			@RequestParam(defaultValue = "0") int page,
			@Parameter(description = "Page size, 1-100; 20 by default.", example = "20")
			@RequestParam(required = false) Integer size) {
		return workloadService.getYearWorkloads(academicYearId, unitId, status, variant, page, size);
	}
}
