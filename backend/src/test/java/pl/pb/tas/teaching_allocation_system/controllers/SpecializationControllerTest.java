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
import pl.pb.tas.teaching_allocation_system.models.CreateSpecializationRequest;
import pl.pb.tas.teaching_allocation_system.models.SpecializationResponse;
import pl.pb.tas.teaching_allocation_system.models.TeacherSpecializationItem;
import pl.pb.tas.teaching_allocation_system.models.UpdateSpecializationRequest;
import pl.pb.tas.teaching_allocation_system.security.SecurityConfig;
import pl.pb.tas.teaching_allocation_system.services.SpecializationService;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SpecializationController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class SpecializationControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private SpecializationService specializationService;

	@Test
	void listsAndGetsSpecializations() throws Exception {
		SpecializationResponse ai = new SpecializationResponse(1L, "AI", "Sztuczna inteligencja", null);
		when(specializationService.getSpecializations()).thenReturn(List.of(ai));
		when(specializationService.getSpecialization(1L)).thenReturn(ai);

		mockMvc.perform(get("/api/v1/specializations"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].code").value("AI"));

		mockMvc.perform(get("/api/v1/specializations/1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(1));
	}

	@Test
	void createsUpdatesAndRejectsDuplicateCode() throws Exception {
		SpecializationResponse created = new SpecializationResponse(1L, "AI", "Sztuczna inteligencja", "Opis");
		when(specializationService.createSpecialization(any(CreateSpecializationRequest.class))).thenReturn(created);
		when(specializationService.updateSpecialization(eq(1L), any(UpdateSpecializationRequest.class)))
				.thenReturn(new SpecializationResponse(1L, "AI", "AI i ML", null));

		mockMvc.perform(post("/api/v1/specializations")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "code": "AI",
								  "name": "Sztuczna inteligencja",
								  "description": "Opis"
								}
								"""))
				.andExpect(status().isCreated())
				.andExpect(header().string("Location", "http://localhost/api/v1/specializations/1"))
				.andExpect(jsonPath("$.code").value("AI"));

		mockMvc.perform(put("/api/v1/specializations/1")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "code": "AI",
								  "name": "AI i ML"
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value("AI i ML"));

		when(specializationService.createSpecialization(any(CreateSpecializationRequest.class)))
				.thenThrow(new ApplicationException(ErrorCode.CONFLICT, "Specialization with code AI already exists."));

		mockMvc.perform(post("/api/v1/specializations")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "code": "AI",
								  "name": "Duplicate"
								}
								"""))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CONFLICT"));
	}

	@Test
	void getsAndReplacesTeacherSpecializationsAndRejectsInvalidLevel() throws Exception {
		when(specializationService.getTeacherSpecializations(7L)).thenReturn(List.of(
				new TeacherSpecializationItem(1L, "AI", "Sztuczna inteligencja", (short) 3)));
		when(specializationService.replaceTeacherSpecializations(eq(7L), anyList())).thenReturn(List.of(
				new TeacherSpecializationItem(1L, "AI", "Sztuczna inteligencja", (short) 2)));

		mockMvc.perform(get("/api/v1/teachers/7/specializations"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].level").value(3));

		mockMvc.perform(put("/api/v1/teachers/7/specializations")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								[
								  { "specializationId": 1, "level": 2 }
								]
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].level").value(2));

		mockMvc.perform(put("/api/v1/teachers/7/specializations")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								[
								  { "specializationId": 1, "level": 4 }
								]
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
	}
}
