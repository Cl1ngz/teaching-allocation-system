package pl.pb.tas.teaching_allocation_system.controllers;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.exceptions.GlobalExceptionHandler;
import pl.pb.tas.teaching_allocation_system.models.CreateTeacherRequest;
import pl.pb.tas.teaching_allocation_system.models.PageResponse;
import pl.pb.tas.teaching_allocation_system.models.TeacherDetail;
import pl.pb.tas.teaching_allocation_system.models.TeacherListItem;
import pl.pb.tas.teaching_allocation_system.models.UpdateTeacherRequest;
import pl.pb.tas.teaching_allocation_system.security.SecurityConfig;
import pl.pb.tas.teaching_allocation_system.services.TeacherService;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TeacherController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class TeacherControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private TeacherService teacherService;

	@Test
	void returnsEmptyPage() throws Exception {
		when(teacherService.getTeachers(null, null, null, 0, null, null))
				.thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

		mockMvc.perform(get("/api/v1/teachers").accept(MediaType.APPLICATION_JSON))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content").isArray())
				.andExpect(jsonPath("$.content").isEmpty())
				.andExpect(jsonPath("$.page").value(0))
				.andExpect(jsonPath("$.size").value(20))
				.andExpect(jsonPath("$.totalElements").value(0))
				.andExpect(jsonPath("$.totalPages").value(0));
	}

	@Test
	void returnsTeacherWithoutEmployment() throws Exception {
		TeacherListItem teacher = new TeacherListItem(
				7L, "Anna", "Nowak", "anna@example.com",
				"DR", "doktor", null, null, null, true);
		when(teacherService.getTeachers(null, null, null, 0, null, null))
				.thenReturn(new PageResponse<>(List.of(teacher), 0, 20, 1, 1));

		mockMvc.perform(get("/api/v1/teachers"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].id").value(7))
				.andExpect(jsonPath("$.content[0].unitName").value((Object) null))
				.andExpect(jsonPath("$.content[0].positionName").value((Object) null))
				.andExpect(jsonPath("$.content[0].active").value(true));
	}

	@Test
	void passesListFiltersToService() throws Exception {
		when(teacherService.getTeachers(eq(true), eq(3L), eq("kowal"), eq(0), isNull(), isNull()))
				.thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

		mockMvc.perform(get("/api/v1/teachers")
						.param("active", "true")
						.param("unitId", "3")
						.param("q", "kowal"))
				.andExpect(status().isOk());
	}

	@Test
	void passesSortParameterToService() throws Exception {
		when(teacherService.getTeachers(isNull(), isNull(), isNull(), eq(0), isNull(),
				eq(new String[]{"lastName:desc"})))
				.thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

		mockMvc.perform(get("/api/v1/teachers").param("sort", "lastName:desc"))
				.andExpect(status().isOk());
	}

	@Test
	void rejectsInvalidSize() throws Exception {
		mockMvc.perform(get("/api/v1/teachers").param("size", "101"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.errorId").isNotEmpty())
				.andExpect(jsonPath("$.timestamp").isNotEmpty());
	}

	@Test
	void rejectsUnsupportedSortWithoutExposingInput() throws Exception {
		when(teacherService.getTeachers(isNull(), isNull(), isNull(), eq(0), isNull(), any(String[].class)))
				.thenThrow(ApplicationException.invalidField("sort", "SortValidColumn", "unsupported sort field"));

		mockMvc.perform(get("/api/v1/teachers").param("sort", "privateColumn:asc"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.detail").value("Request validation failed."))
				.andExpect(jsonPath("$.errors[0].field").value("sort"))
				.andExpect(jsonPath("$.errors[0].code").value("SortValidColumn"))
				.andExpect(jsonPath("$.errorId").isNotEmpty())
				.andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.not(
						org.hamcrest.Matchers.containsString("privateColumn"))));
	}

	@Test
	void returnsUnifiedNotFoundAndMethodNotAllowedErrors() throws Exception {
		mockMvc.perform(get("/api/v1/unknown"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"))
				.andExpect(jsonPath("$.errorId").isNotEmpty())
				.andExpect(jsonPath("$.timestamp").isNotEmpty());

		mockMvc.perform(delete("/api/v1/teachers"))
				.andExpect(status().isMethodNotAllowed())
				.andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"))
				.andExpect(jsonPath("$.errorId").isNotEmpty())
				.andExpect(jsonPath("$.timestamp").isNotEmpty());
	}

	@Test
	void mapsDatabaseFailureToServiceUnavailable() throws Exception {
		when(teacherService.getTeachers(null, null, null, 0, null, null))
				.thenThrow(new org.springframework.dao.DataAccessResourceFailureException("down"));

		mockMvc.perform(get("/api/v1/teachers"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"))
				.andExpect(jsonPath("$.status").value(503))
				.andExpect(jsonPath("$.detail").value("The service is temporarily unavailable. Try again later."))
				.andExpect(jsonPath("$.errorId").isNotEmpty())
				.andExpect(jsonPath("$.timestamp").isNotEmpty())
				.andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.not(
						org.hamcrest.Matchers.containsString("down"))));
	}

	@Test
	void createsTeacherWithLocationHeader() throws Exception {
		TeacherDetail created = new TeacherDetail(
				12L, "Jan", "Kowalski", "jan.kowalski@pb.edu.pl", "USOS-1", true,
				2L, "DR", "doktor", null, null, null, List.of(), List.of());
		when(teacherService.createTeacher(any(CreateTeacherRequest.class))).thenReturn(created);

		mockMvc.perform(post("/api/v1/teachers")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "firstName": "Jan",
								  "lastName": "Kowalski",
								  "email": "Jan.Kowalski@pb.edu.pl",
								  "academicDegreeId": 2,
								  "usosId": "USOS-1"
								}
								"""))
				.andExpect(status().isCreated())
				.andExpect(header().string("Location", "http://localhost/api/v1/teachers/12"))
				.andExpect(jsonPath("$.id").value(12))
				.andExpect(jsonPath("$.email").value("jan.kowalski@pb.edu.pl"))
				.andExpect(jsonPath("$.currentUnitId").value((Object) null));
	}

	@Test
	void validatesCreateTeacherRequestBody() throws Exception {
		mockMvc.perform(post("/api/v1/teachers")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "firstName": "",
								  "lastName": "Kowalski",
								  "email": "not-an-email",
								  "academicDegreeId": null
								}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.errors").isArray());
	}

	@Test
	void returnsFieldErrorForNonExistentAcademicDegree() throws Exception {
		when(teacherService.createTeacher(any(CreateTeacherRequest.class)))
				.thenThrow(ApplicationException.invalidField(
						"academicDegreeId", "Exists", "academic degree does not exist"));

		mockMvc.perform(post("/api/v1/teachers")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "firstName": "Jan",
								  "lastName": "Kowalski",
								  "email": "jan@pb.edu.pl",
								  "academicDegreeId": 999
								}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.errors[0].field").value("academicDegreeId"));
	}

	@Test
	void returnsTeacherDetailsAndNotFound() throws Exception {
		TeacherDetail detail = new TeacherDetail(
				7L, "Jan", "Kowalski", "jan@pb.edu.pl", null, true,
				2L, "DR", "doktor", 3L, "Katedra", "adiunkt", List.of(), List.of());
		when(teacherService.getTeacher(7L)).thenReturn(detail);
		when(teacherService.getTeacher(99L))
				.thenThrow(ApplicationException.notFound("teacher"));

		mockMvc.perform(get("/api/v1/teachers/7"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(7))
				.andExpect(jsonPath("$.currentUnitId").value(3));

		mockMvc.perform(get("/api/v1/teachers/99"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

	@Test
	void updatesAndTogglesTeacherActive() throws Exception {
		TeacherDetail updated = new TeacherDetail(
				7L, "Jan", "Nowak", "jan.nowak@pb.edu.pl", null, true,
				3L, "DR_HAB", "doktor habilitowany", null, null, null, List.of(), List.of());
		when(teacherService.updateTeacher(eq(7L), any(UpdateTeacherRequest.class))).thenReturn(updated);
		when(teacherService.setActive(7L, false)).thenReturn(new TeacherDetail(
				7L, "Jan", "Nowak", "jan.nowak@pb.edu.pl", null, false,
				3L, "DR_HAB", "doktor habilitowany", null, null, null, List.of(), List.of()));
		when(teacherService.setActive(7L, true)).thenReturn(updated);

		mockMvc.perform(put("/api/v1/teachers/7")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "firstName": "Jan",
								  "lastName": "Nowak",
								  "email": "jan.nowak@pb.edu.pl",
								  "academicDegreeId": 3
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.lastName").value("Nowak"));

		mockMvc.perform(post("/api/v1/teachers/7/deactivate"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.active").value(false));

		mockMvc.perform(post("/api/v1/teachers/7/activate"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.active").value(true));
	}
}
