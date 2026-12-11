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

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.exceptions.GlobalExceptionHandler;
import pl.pb.tas.teaching_allocation_system.models.CreateTeacherDutyRequest;
import pl.pb.tas.teaching_allocation_system.models.TeacherDutyResponse;
import pl.pb.tas.teaching_allocation_system.models.UpdateTeacherDutyRequest;
import pl.pb.tas.teaching_allocation_system.models.enums.DutyCategory;
import pl.pb.tas.teaching_allocation_system.security.SecurityConfig;
import pl.pb.tas.teaching_allocation_system.services.TeacherDutyService;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TeacherDutyController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class TeacherDutyControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private TeacherDutyService teacherDutyService;

	@Test
	void listsAndGetsDuties() throws Exception {
		TeacherDutyResponse duty = sampleDuty(10L, new BigDecimal("120.00"));
		when(teacherDutyService.getTeacherDuties(7L, 1L)).thenReturn(List.of(duty));
		when(teacherDutyService.getDuty(10L)).thenReturn(duty);
		when(teacherDutyService.getDuty(99L))
				.thenThrow(new ApplicationException(ErrorCode.NOT_FOUND, "Teacher duty 99 does not exist."));

		mockMvc.perform(get("/api/v1/teachers/7/duties").param("academicYearId", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").value(10))
				.andExpect(jsonPath("$[0].dutyTypeCode").value("DEAN"));

		mockMvc.perform(get("/api/v1/teacher-duties/10"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(10));

		mockMvc.perform(get("/api/v1/teacher-duties/99"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

	@Test
	void createsDutyWithLocationHeader() throws Exception {
		when(teacherDutyService.createDuty(eq(7L), any(CreateTeacherDutyRequest.class)))
				.thenReturn(sampleDuty(15L, new BigDecimal("120.00")));

		mockMvc.perform(post("/api/v1/teachers/7/duties")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "academicYearId": 1,
								  "dutyTypeId": 2
								}
								"""))
				.andExpect(status().isCreated())
				.andExpect(header().string("Location", "/api/v1/teacher-duties/15"))
				.andExpect(jsonPath("$.reductionHours").value(120.0));
	}

	@Test
	void rejectsNegativeReductionHours() throws Exception {
		mockMvc.perform(post("/api/v1/teachers/7/duties")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "academicYearId": 1,
								  "dutyTypeId": 2,
								  "reductionHours": -5
								}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.errors[0].field").value("reductionHours"));
	}

	@Test
	void updatesAndDeletesDuty() throws Exception {
		when(teacherDutyService.updateDuty(eq(10L), any(UpdateTeacherDutyRequest.class)))
				.thenReturn(sampleDuty(10L, new BigDecimal("60.00")));

		mockMvc.perform(put("/api/v1/teacher-duties/10")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "academicYearId": 1,
								  "dutyTypeId": 2,
								  "reductionHours": 60.00
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.reductionHours").value(60.0));

		mockMvc.perform(delete("/api/v1/teacher-duties/10"))
				.andExpect(status().isNoContent());
		verify(teacherDutyService).deleteDuty(10L);
	}

	private static TeacherDutyResponse sampleDuty(Long id, BigDecimal reductionHours) {
		return new TeacherDutyResponse(
				id, 7L, 1L, "2026/2027", 2L, "DEAN", "dziekan",
				DutyCategory.ADMINISTRATIVE, reductionHours, null);
	}
}
