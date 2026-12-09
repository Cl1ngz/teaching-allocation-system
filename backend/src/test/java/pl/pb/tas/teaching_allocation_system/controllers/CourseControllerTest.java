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
import pl.pb.tas.teaching_allocation_system.models.CourseClassHoursItem;
import pl.pb.tas.teaching_allocation_system.models.CourseDetail;
import pl.pb.tas.teaching_allocation_system.models.CourseListItem;
import pl.pb.tas.teaching_allocation_system.models.CreateCourseRequest;
import pl.pb.tas.teaching_allocation_system.models.PageResponse;
import pl.pb.tas.teaching_allocation_system.models.UpdateCourseRequest;
import pl.pb.tas.teaching_allocation_system.security.SecurityConfig;
import pl.pb.tas.teaching_allocation_system.services.CourseService;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CourseController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class CourseControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private CourseService courseService;

	private static final String CREATE_BODY = """
			{
			  "unitId": 5,
			  "code": "INF-101",
			  "name": "Algorytmy i struktury danych",
			  "nameEn": "Algorithms and Data Structures",
			  "ects": 5.0,
			  "usosId": "DEV-C1",
			  "classHours": [
			    {"classTypeId": 1, "hours": 30.0}
			  ]
			}
			""";

	private static final String UPDATE_BODY = """
			{
			  "version": 3,
			  "unitId": 5,
			  "code": "INF-101",
			  "name": "Algorytmy i struktury danych",
			  "nameEn": "Algorithms and Data Structures",
			  "ects": 5.0,
			  "usosId": "DEV-C1",
			  "classHours": [
			    {"classTypeId": 1, "hours": 30.0}
			  ]
			}
			""";

	private static CourseDetail detail() {
		return new CourseDetail(7L, "INF-101", "Algorytmy i struktury danych", "Algorithms and Data Structures",
				new BigDecimal("5.0"), "DEV-C1", false, 3L, 5L, "Katedra Oprogramowania",
				null, null, null,
				List.of(new CourseClassHoursItem(1L, "LECTURE", "wykład", new BigDecimal("30.00"))));
	}

	@Test
	void returnsPaginatedCourses() throws Exception {
		CourseListItem item = new CourseListItem(7L, "INF-101", "Algorytmy i struktury danych",
				"Algorithms and Data Structures", new BigDecimal("5.0"), 5L, "Katedra Oprogramowania", false);
		when(courseService.getCourses(null, null, null, null, 0, null, null))
				.thenReturn(new PageResponse<>(List.of(item), 0, 20, 1, 1));

		mockMvc.perform(get("/api/v1/courses").accept(MediaType.APPLICATION_JSON))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content").isArray())
				.andExpect(jsonPath("$.content[0].code").value("INF-101"))
				.andExpect(jsonPath("$.content[0].unitName").value("Katedra Oprogramowania"))
				.andExpect(jsonPath("$.page").value(0))
				.andExpect(jsonPath("$.totalElements").value(1));
	}

	@Test
	void rejectsInvalidPageSize() throws Exception {
		mockMvc.perform(get("/api/v1/courses").param("size", "101"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.errorId").isNotEmpty());
	}

	@Test
	void acceptsDocumentedSortFormat() throws Exception {
		when(courseService.getCourses(isNull(), isNull(), isNull(), isNull(), eq(0), isNull(), any(String[].class)))
				.thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

		mockMvc.perform(get("/api/v1/courses").param("sort", "name,asc"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content").isEmpty());
	}

	@Test
	void acceptsStudyProgramFilter() throws Exception {
		when(courseService.getCourses(null, 9L, null, null, 0, null, null))
				.thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

		mockMvc.perform(get("/api/v1/courses").param("studyProgramId", "9"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content").isEmpty());
	}

	@Test
	void returnsCourseDetailWithClassHours() throws Exception {
		when(courseService.getCourse(7L)).thenReturn(detail());

		mockMvc.perform(get("/api/v1/courses/7"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.code").value("INF-101"))
				.andExpect(jsonPath("$.unitName").value("Katedra Oprogramowania"))
				.andExpect(jsonPath("$.version").value(3))
				.andExpect(jsonPath("$.active").value(false))
				.andExpect(jsonPath("$.classHours[0].classTypeCode").value("LECTURE"))
				.andExpect(jsonPath("$.classHours[0].classTypeName").value("wykład"))
				.andExpect(jsonPath("$.classHours[0].hours").value(30.0));
	}

	@Test
	void missingCourseIsAProblemResponse() throws Exception {
		when(courseService.getCourse(999L))
				.thenThrow(new ApplicationException(ErrorCode.NOT_FOUND, "Course 999 does not exist."));

		mockMvc.perform(get("/api/v1/courses/999"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"))
				.andExpect(jsonPath("$.detail").value("Course 999 does not exist."))
				.andExpect(jsonPath("$.errorId").isNotEmpty())
				.andExpect(jsonPath("$.timestamp").isNotEmpty());
	}

	@Test
	void createReturnsLocationAndBody() throws Exception {
		when(courseService.createCourse(any(CreateCourseRequest.class))).thenReturn(detail());

		mockMvc.perform(post("/api/v1/courses")
						.contentType(MediaType.APPLICATION_JSON)
						.content(CREATE_BODY))
				.andExpect(status().isCreated())
				.andExpect(header().string("Location", "/api/v1/courses/7"))
				.andExpect(jsonPath("$.id").value(7));
	}

	@Test
	void createRejectsInvalidBodyWithFieldErrors() throws Exception {
		mockMvc.perform(post("/api/v1/courses")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "unitId": null,
								  "code": "",
								  "name": "",
								  "ects": -1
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
	void createRequiresClassHours() throws Exception {
		mockMvc.perform(post("/api/v1/courses")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "unitId": 5,
								  "code": "INF-101",
								  "name": "Algorytmy i struktury danych",
								  "ects": 5.0
								}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.errors[0].field").value("classHours"));
	}

	@Test
	void validationErrorResponseListsFieldErrors() throws Exception {
		when(courseService.updateCourse(eq(7L), any(UpdateCourseRequest.class)))
				.thenThrow(ApplicationException.invalidField("unitId", "ActiveUnit", "unit must be active"));

		mockMvc.perform(put("/api/v1/courses/7")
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
		when(courseService.updateCourse(eq(7L), any(UpdateCourseRequest.class)))
				.thenThrow(new ApplicationException(ErrorCode.CONFLICT,
						"The course was changed by someone else. Reload it and try again."));

		mockMvc.perform(put("/api/v1/courses/7")
						.contentType(MediaType.APPLICATION_JSON)
						.content(UPDATE_BODY))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CONFLICT"))
				.andExpect(jsonPath("$.detail").value("The course was changed by someone else. Reload it and try again."))
				.andExpect(jsonPath("$.errorId").isNotEmpty());
	}

	@Test
	void activateMapsConflictToProblemResponse() throws Exception {
		when(courseService.setActive(7L, true))
				.thenThrow(new ApplicationException(ErrorCode.CONFLICT, "Course 7 is already active."));

		mockMvc.perform(post("/api/v1/courses/7/activate"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CONFLICT"))
				.andExpect(jsonPath("$.errorId").isNotEmpty());
	}

	@Test
	void deactivateCallsServiceWithFalse() throws Exception {
		when(courseService.setActive(7L, false)).thenReturn(detail());

		mockMvc.perform(post("/api/v1/courses/7/deactivate"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.active").value(false));
	}
}
