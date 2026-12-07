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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import pl.pb.tas.teaching_allocation_system.exceptions.ApiErrorResponse;
import pl.pb.tas.teaching_allocation_system.models.PensumRecalculationResult;
import pl.pb.tas.teaching_allocation_system.models.TeacherPensumResponse;
import pl.pb.tas.teaching_allocation_system.services.PensumService;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Pensum", description = "Yearly teaching load (pensum) of teachers calculated from employments, rules and reductions")
public class PensumController {

	private static final String RECALCULATION_EXAMPLE = """
			{
			  "academicYearId": 3,
			  "academicYearLabel": "2026/2027",
			  "recalculatedCount": 14,
			  "warnings": [
			    {
			      "teacherId": 9,
			      "employmentId": 21,
			      "type": "NO_PENSUM_RULE",
			      "message": "No pensum rule for position INSTRUKTOR, group RESEARCH, employment PRIMARY on 2026-10-01; employment skipped."
			    },
			    {
			      "teacherId": 13,
			      "employmentId": null,
			      "type": "NO_EMPLOYMENT",
			      "message": "No employment in academic year 2026/2027; pensum not calculated."
			    }
			  ]
			}
			""";

	private static final String PENSUM_EXAMPLE = """
			{
			  "teacherId": 7,
			  "academicYearId": 3,
			  "academicYearLabel": "2026/2027",
			  "baseHours": 329.75,
			  "reductionHours": 30.00,
			  "effectiveHours": 299.75,
			  "calculatedAt": "2026-12-07T17:00:00Z",
			  "stale": false,
			  "employments": [
			    {
			      "employmentId": 12,
			      "positionCode": "PROFESOR_UCZELNI",
			      "positionName": "profesor uczelni",
			      "employeeGroup": "RESEARCH_TEACHING",
			      "employmentType": "PRIMARY",
			      "fte": 1.00,
			      "countedFrom": "2026-10-01",
			      "countedTo": "2027-09-30",
			      "ruleAnnualHours": 240.00,
			      "periodShare": 1.0000,
			      "hours": 240.00
			    },
			    {
			      "employmentId": 13,
			      "positionCode": "ADIUNKT",
			      "positionName": "adiunkt",
			      "employeeGroup": "TEACHING",
			      "employmentType": "SECONDARY",
			      "fte": 0.50,
			      "countedFrom": "2026-10-01",
			      "countedTo": "2027-03-31",
			      "ruleAnnualHours": 360.00,
			      "periodShare": 0.4986,
			      "hours": 89.75
			    }
			  ],
			  "warnings": []
			}
			""";

	private static final String MISSING_YEAR_PARAMETER_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Bad Request",
			  "status": 400,
			  "detail": "The request is malformed or unreadable.",
			  "instance": "/api/v1/teachers/7/pensums",
			  "code": "MALFORMED_REQUEST",
			  "timestamp": "2026-12-07T17:00:05Z",
			  "errorId": "6f9619ff-8b86-d011-b42d-00cf4fc964ff"
			}
			""";

	private static final String YEAR_NOT_FOUND_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Not Found",
			  "status": 404,
			  "detail": "Academic year 99 does not exist.",
			  "instance": "/api/v1/academic-years/99/pensums/recalculate",
			  "code": "NOT_FOUND",
			  "timestamp": "2026-12-07T17:00:10Z",
			  "errorId": "3f2504e0-4f89-11d3-9a0c-0305e82c3301"
			}
			""";

	private static final String TEACHER_NOT_FOUND_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Not Found",
			  "status": 404,
			  "detail": "Teacher 99 does not exist.",
			  "instance": "/api/v1/teachers/99/pensums/recalculate",
			  "code": "NOT_FOUND",
			  "timestamp": "2026-12-07T17:00:10Z",
			  "errorId": "3f2504e0-4f89-11d3-9a0c-0305e82c3301"
			}
			""";

	private static final String PENSUM_NOT_CALCULATED_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Not Found",
			  "status": 404,
			  "detail": "The pensum of teacher 7 has not been calculated for academic year 2026/2027.",
			  "instance": "/api/v1/teachers/7/pensums",
			  "code": "NOT_FOUND",
			  "timestamp": "2026-12-07T17:00:10Z",
			  "errorId": "3f2504e0-4f89-11d3-9a0c-0305e82c3301"
			}
			""";

	private static final String NO_EMPLOYMENT_CONFLICT_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Conflict",
			  "status": 409,
			  "detail": "Teacher 7 has no employment in academic year 2026/2027; the pensum was not calculated.",
			  "instance": "/api/v1/teachers/7/pensums/recalculate",
			  "code": "CONFLICT",
			  "timestamp": "2026-12-07T17:00:20Z",
			  "errorId": "c9bf9e57-1685-4c89-bafb-ff5af830be8a"
			}
			""";

	private static final String SERVICE_UNAVAILABLE_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Service Unavailable",
			  "status": 503,
			  "detail": "The service is temporarily unavailable. Try again later.",
			  "instance": "/api/v1/teachers/7/pensums",
			  "code": "SERVICE_UNAVAILABLE",
			  "timestamp": "2026-12-07T17:00:25Z",
			  "errorId": "f47ac10b-58cc-4372-a567-0e02b2c3d479"
			}
			""";

	private static final String INTERNAL_ERROR_EXAMPLE = """
			{
			  "type": "about:blank",
			  "title": "Internal Server Error",
			  "status": 500,
			  "detail": "An unexpected error occurred.",
			  "instance": "/api/v1/teachers/7/pensums",
			  "code": "INTERNAL_ERROR",
			  "timestamp": "2026-12-07T17:00:30Z",
			  "errorId": "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d"
			}
			""";

	private final PensumService pensumService;

	public PensumController(PensumService pensumService) {
		this.pensumService = pensumService;
	}

	@PostMapping("/academic-years/{academicYearId}/pensums/recalculate")
	@Operation(
			summary = "Recalculate the pensum of all active teachers in an academic year",
			description = "For each active teacher: base = sum of annualHours x fte x (employment days in the year / days "
					+ "of the year), rounded to 0.01; reductions = sum of teacher duties, at most the base. "
					+ "Overwrites existing snapshots. Missing rules and teachers without an employment in the year "
					+ "do not stop the run and are returned as warnings.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Recalculated; number of teachers and warnings",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = PensumRecalculationResult.class),
							examples = @ExampleObject(value = RECALCULATION_EXAMPLE))),
			@ApiResponse(responseCode = "400", description = "Malformed path parameter (MALFORMED_REQUEST)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = MISSING_YEAR_PARAMETER_EXAMPLE))),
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
	public PensumRecalculationResult recalculateYear(
			@Parameter(description = "Academic year id", example = "3") @PathVariable long academicYearId) {
		return pensumService.recalculateYear(academicYearId);
	}

	@PostMapping("/teachers/{teacherId}/pensums/recalculate")
	@Operation(
			summary = "Recalculate the pensum of one teacher",
			description = "Same calculation as for the whole year, for one teacher. Overwrites the existing snapshot "
					+ "and calculatedAt. Returns the snapshot with the breakdown by employment and warnings.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Recalculated pensum",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = TeacherPensumResponse.class),
							examples = @ExampleObject(value = PENSUM_EXAMPLE))),
			@ApiResponse(responseCode = "400", description = "Missing or malformed academicYearId (MALFORMED_REQUEST)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = MISSING_YEAR_PARAMETER_EXAMPLE))),
			@ApiResponse(responseCode = "404", description = "Teacher or academic year not found (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = {
									@ExampleObject(name = "Teacher not found", value = TEACHER_NOT_FOUND_EXAMPLE),
									@ExampleObject(name = "Academic year not found", value = YEAR_NOT_FOUND_EXAMPLE)
							})),
			@ApiResponse(responseCode = "409", description = "Teacher has no employment in the academic year (CONFLICT)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = NO_EMPLOYMENT_CONFLICT_EXAMPLE))),
			@ApiResponse(responseCode = "503", description = "Database unavailable (SERVICE_UNAVAILABLE)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = SERVICE_UNAVAILABLE_EXAMPLE))),
			@ApiResponse(responseCode = "500", description = "Unexpected server error (INTERNAL_ERROR)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = INTERNAL_ERROR_EXAMPLE)))
	})
	public TeacherPensumResponse recalculateTeacher(
			@Parameter(description = "Teacher id", example = "7") @PathVariable long teacherId,
			@Parameter(description = "Academic year id", example = "3", required = true)
			@RequestParam long academicYearId) {
		return pensumService.recalculateTeacher(teacherId, academicYearId);
	}

	@GetMapping("/teachers/{teacherId}/pensums")
	@Operation(
			summary = "Get the saved pensum of a teacher",
			description = "Returns the saved snapshot (base, reduction, effective, calculatedAt) with the breakdown by "
					+ "employment calculated from the current data. stale = true means the current data gives other "
					+ "totals than the snapshot and the pensum should be recalculated.")
	@ApiResponses({
			@ApiResponse(responseCode = "200", description = "Saved pensum with the breakdown",
					content = @Content(mediaType = "application/json",
							schema = @Schema(implementation = TeacherPensumResponse.class),
							examples = @ExampleObject(value = PENSUM_EXAMPLE))),
			@ApiResponse(responseCode = "400", description = "Missing or malformed academicYearId (MALFORMED_REQUEST)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = @ExampleObject(value = MISSING_YEAR_PARAMETER_EXAMPLE))),
			@ApiResponse(responseCode = "404",
					description = "Teacher or academic year not found, or the pensum has not been calculated (NOT_FOUND)",
					content = @Content(mediaType = "application/problem+json",
							schema = @Schema(implementation = ApiErrorResponse.class),
							examples = {
									@ExampleObject(name = "Pensum not calculated", value = PENSUM_NOT_CALCULATED_EXAMPLE),
									@ExampleObject(name = "Teacher not found", value = TEACHER_NOT_FOUND_EXAMPLE)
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
	public TeacherPensumResponse getPensum(
			@Parameter(description = "Teacher id", example = "7") @PathVariable long teacherId,
			@Parameter(description = "Academic year id", example = "3", required = true)
			@RequestParam long academicYearId) {
		return pensumService.getPensum(teacherId, academicYearId);
	}
}
