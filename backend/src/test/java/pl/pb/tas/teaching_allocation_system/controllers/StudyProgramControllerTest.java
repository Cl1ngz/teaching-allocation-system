package pl.pb.tas.teaching_allocation_system.controllers;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import pl.pb.tas.teaching_allocation_system.exceptions.GlobalExceptionHandler;
import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.PageResponse;
import pl.pb.tas.teaching_allocation_system.models.StudyProgramCourseItem;
import pl.pb.tas.teaching_allocation_system.models.StudyProgramCoursesResponse;
import pl.pb.tas.teaching_allocation_system.models.StudyProgramDetail;
import pl.pb.tas.teaching_allocation_system.models.StudyProgramListItem;
import pl.pb.tas.teaching_allocation_system.models.enums.StudyLevel;
import pl.pb.tas.teaching_allocation_system.security.SecurityConfig;
import pl.pb.tas.teaching_allocation_system.services.StudyProgramService;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(StudyProgramController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class StudyProgramControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private StudyProgramService studyProgramService;

	private static final String CREATE_BODY = """
			{
			  "unitId": 1,
			  "code": "INF-B",
			  "name": "Informatyka",
			  "level": "BACHELOR",
			  "usosId": "DEV-SP1"
			}
			""";

	private static final String UPDATE_BODY = """
			{
			  "version": 3,
			  "unitId": 1,
			  "code": "INF-B",
			  "name": "Informatyka",
			  "level": "BACHELOR",
			  "usosId": "DEV-SP1"
			}
			""";

	private static final String COURSES_BODY = """
			{
			  "version": 3,
			  "courses": [
			    {"courseId": 7, "semesterNo": 1, "mandatory": true},
			    {"courseId": 12, "semesterNo": 4, "mandatory": false}
			  ]
			}
			""";

	private static StudyProgramDetail detail() {
		return new StudyProgramDetail(7L, "INF-B", "Informatyka", StudyLevel.BACHELOR, "DEV-SP1",
				true, 3L, 1L, "Wydział Informatyki");
	}

	private static StudyProgramCoursesResponse coursesResponse() {
		return new StudyProgramCoursesResponse(4L, List.of(
				new StudyProgramCourseItem(7L, "INF-101", "Algorytmy i struktury danych",
						new BigDecimal("5.0"), (short) 1, true),
				new StudyProgramCourseItem(12L, "INF-102", "Bazy danych",
						new BigDecimal("6.0"), (short) 4, false)));
	}

	@Test
	void returnsPaginatedStudyPrograms() throws Exception {
		StudyProgramListItem item = new StudyProgramListItem(7L, "INF-B", "Informatyka",
				StudyLevel.BACHELOR, "DEV-SP1", true, 1L, "Wydział Informatyki");
		when(studyProgramService.getStudyPrograms(null, null, null, 0, null, null))
				.thenReturn(new PageResponse<>(List.of(item), 0, 20, 1, 1));

		mockMvc.perform(get("/api/v1/study-programs").accept(MediaType.APPLICATION_JSON))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content").isArray())
				.andExpect(jsonPath("$.content[0].code").value("INF-B"))
				.andExpect(jsonPath("$.content[0].level").value("BACHELOR"))
				.andExpect(jsonPath("$.content[0].unitName").value("Wydział Informatyki"))
				.andExpect(jsonPath("$.page").value(0))
				.andExpect(jsonPath("$.totalElements").value(1));
	}

	@Test
	void rejectsInvalidPageSize() throws Exception {
		mockMvc.perform(get("/api/v1/study-programs").param("size", "101"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.errorId").isNotEmpty());
	}

	@Test
	void returnsStudyProgramDetail() throws Exception {
		when(studyProgramService.getStudyProgram(7L)).thenReturn(detail());

		mockMvc.perform(get("/api/v1/study-programs/7"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.code").value("INF-B"))
				.andExpect(jsonPath("$.level").value("BACHELOR"))
				.andExpect(jsonPath("$.usosId").value("DEV-SP1"))
				.andExpect(jsonPath("$.version").value(3))
				.andExpect(jsonPath("$.unitName").value("Wydział Informatyki"));
	}

	@Test
	void missingStudyProgramIsAProblemResponse() throws Exception {
		when(studyProgramService.getStudyProgram(999L))
				.thenThrow(new ApplicationException(ErrorCode.NOT_FOUND, "Study program 999 does not exist."));

		mockMvc.perform(get("/api/v1/study-programs/999"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"))
				.andExpect(jsonPath("$.detail").value("Study program 999 does not exist."))
				.andExpect(jsonPath("$.errorId").isNotEmpty())
				.andExpect(jsonPath("$.timestamp").isNotEmpty());
	}

	@Test
	void createReturnsLocationAndBody() throws Exception {
		when(studyProgramService.createStudyProgram(any())).thenReturn(detail());

		mockMvc.perform(post("/api/v1/study-programs")
						.contentType(MediaType.APPLICATION_JSON)
						.content(CREATE_BODY))
				.andExpect(status().isCreated())
				.andExpect(header().string("Location", "/api/v1/study-programs/7"))
				.andExpect(jsonPath("$.id").value(7));
	}

	@Test
	void createRejectsInvalidBodyWithFieldErrors() throws Exception {
		mockMvc.perform(post("/api/v1/study-programs")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "unitId": null,
								  "code": "",
								  "name": "",
								  "level": null
								}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.detail").value("Request validation failed."))
				.andExpect(jsonPath("$.errors").isNotEmpty())
				.andExpect(jsonPath("$.errors[0].field").isNotEmpty())
				.andExpect(jsonPath("$.errors[0].code").isNotEmpty())
				.andExpect(jsonPath("$.errors[0].message").isNotEmpty())
				.andExpect(jsonPath("$.errorId").isNotEmpty())
				.andExpect(jsonPath("$.timestamp").isNotEmpty());
	}

	@Test
	void validationErrorResponseListsFieldErrors() throws Exception {
		when(studyProgramService.updateStudyProgram(eq(7L), any()))
				.thenThrow(ApplicationException.invalidField("unitId", "ActiveUnit", "unit must be active"));

		mockMvc.perform(put("/api/v1/study-programs/7")
						.contentType(MediaType.APPLICATION_JSON)
						.content(UPDATE_BODY))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.detail").value("Request validation failed."))
				.andExpect(jsonPath("$.errors[0].field").value("unitId"))
				.andExpect(jsonPath("$.errors[0].code").value("ActiveUnit"))
				.andExpect(jsonPath("$.errors[0].message").value("unit must be active"))
				.andExpect(jsonPath("$.errorId").isNotEmpty());
	}

	@Test
	void updateMapsConflictToProblemResponse() throws Exception {
		when(studyProgramService.updateStudyProgram(eq(7L), any()))
				.thenThrow(new ApplicationException(ErrorCode.CONFLICT,
						"The study program was changed by someone else. Reload it and try again."));

		mockMvc.perform(put("/api/v1/study-programs/7")
						.contentType(MediaType.APPLICATION_JSON)
						.content(UPDATE_BODY))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CONFLICT"))
				.andExpect(jsonPath("$.detail").value("The study program was changed by someone else. Reload it and try again."))
				.andExpect(jsonPath("$.errorId").isNotEmpty());
	}

	@Test
	void activateMapsConflictToProblemResponse() throws Exception {
		when(studyProgramService.setActive(7L, true))
				.thenThrow(new ApplicationException(ErrorCode.CONFLICT, "Study program 7 is already active."));

		mockMvc.perform(post("/api/v1/study-programs/7/activate"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CONFLICT"))
				.andExpect(jsonPath("$.errorId").isNotEmpty());
	}

	@Test
	void deactivateCallsServiceWithFalse() throws Exception {
		when(studyProgramService.setActive(7L, false)).thenReturn(
				new StudyProgramDetail(7L, "INF-B", "Informatyka", StudyLevel.BACHELOR, "DEV-SP1",
						false, 4L, 1L, "Wydział Informatyki"));

		mockMvc.perform(post("/api/v1/study-programs/7/deactivate"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.active").value(false));
	}

	@Test
	void getProgramCoursesReturnsVersionAndItems() throws Exception {
		when(studyProgramService.getProgramCourses(7L)).thenReturn(coursesResponse());

		mockMvc.perform(get("/api/v1/study-programs/7/courses"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(4))
				.andExpect(jsonPath("$.courses").isArray())
				.andExpect(jsonPath("$.courses[0].courseId").value(7))
				.andExpect(jsonPath("$.courses[0].semesterNo").value(1))
				.andExpect(jsonPath("$.courses[0].mandatory").value(true))
				.andExpect(jsonPath("$.courses[1].courseId").value(12))
				.andExpect(jsonPath("$.courses[1].semesterNo").value(4))
				.andExpect(jsonPath("$.courses[1].mandatory").value(false));
	}

	@Test
	void missingProgramOnCoursePlanIsAProblemResponse() throws Exception {
		when(studyProgramService.getProgramCourses(999L))
				.thenThrow(new ApplicationException(ErrorCode.NOT_FOUND, "Study program 999 does not exist."));

		mockMvc.perform(get("/api/v1/study-programs/999/courses"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"))
				.andExpect(jsonPath("$.errorId").isNotEmpty());
	}

	@Test
	void replaceProgramCoursesReturnsNewVersionAndItems() throws Exception {
		when(studyProgramService.replaceProgramCourses(eq(7L), any())).thenReturn(coursesResponse());

		mockMvc.perform(put("/api/v1/study-programs/7/courses")
						.contentType(MediaType.APPLICATION_JSON)
						.content(COURSES_BODY))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.version").value(4))
				.andExpect(jsonPath("$.courses").isArray())
				.andExpect(jsonPath("$.courses[0].courseId").value(7))
				.andExpect(jsonPath("$.courses[1].courseId").value(12));
	}

	@Test
	void replaceProgramCoursesRejectsSemesterOutOfRange() throws Exception {
		mockMvc.perform(put("/api/v1/study-programs/7/courses")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "version": 3,
								  "courses": [
								    {"courseId": 7, "semesterNo": 1, "mandatory": true},
								    {"courseId": 12, "semesterNo": 13, "mandatory": false}
								  ]
								}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.errors").isNotEmpty())
				.andExpect(jsonPath("$.errors[0].message").isNotEmpty())
				.andExpect(jsonPath("$.errorId").isNotEmpty());
	}

	@Test
	void replaceProgramCoursesRequiresVersion() throws Exception {
		mockMvc.perform(put("/api/v1/study-programs/7/courses")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "courses": [
								    {"courseId": 7, "semesterNo": 1, "mandatory": true}
								  ]
								}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.errors[0].field").value("version"));
	}
}
