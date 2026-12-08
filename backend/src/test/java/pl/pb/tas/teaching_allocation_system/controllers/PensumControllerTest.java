package pl.pb.tas.teaching_allocation_system.controllers;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.exceptions.GlobalExceptionHandler;
import pl.pb.tas.teaching_allocation_system.models.PensumEmploymentItem;
import pl.pb.tas.teaching_allocation_system.models.PensumRecalculationResult;
import pl.pb.tas.teaching_allocation_system.models.PensumWarning;
import pl.pb.tas.teaching_allocation_system.models.TeacherPensumResponse;
import pl.pb.tas.teaching_allocation_system.models.enums.EmployeeGroup;
import pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType;
import pl.pb.tas.teaching_allocation_system.models.enums.PensumWarningType;
import pl.pb.tas.teaching_allocation_system.security.SecurityConfig;
import pl.pb.tas.teaching_allocation_system.services.PensumService;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PensumController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class PensumControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private PensumService pensumService;

	@Test
	void recalculatesWholeYearWithWarnings() throws Exception {
		when(pensumService.recalculateYear(3L)).thenReturn(new PensumRecalculationResult(3L, "2026/2027", 14, List.of(
				new PensumWarning(13L, null, PensumWarningType.NO_EMPLOYMENT, "No employment in academic year 2026/2027."))));

		mockMvc.perform(post("/api/v1/academic-years/3/pensums/recalculate"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.recalculatedCount").value(14))
				.andExpect(jsonPath("$.warnings[0].type").value("NO_EMPLOYMENT"))
				.andExpect(jsonPath("$.warnings[0].teacherId").value(13));
	}

	@Test
	void unknownYearIsNotFound() throws Exception {
		when(pensumService.recalculateYear(99L))
				.thenThrow(new ApplicationException(ErrorCode.NOT_FOUND, "Academic year 99 does not exist."));

		mockMvc.perform(post("/api/v1/academic-years/99/pensums/recalculate"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

	@Test
	void recalculatesOneTeacher() throws Exception {
		when(pensumService.recalculateTeacher(7L, 3L)).thenReturn(sample(false));

		mockMvc.perform(post("/api/v1/teachers/7/pensums/recalculate").param("academicYearId", "3"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.baseHours").value(240.00))
				.andExpect(jsonPath("$.effectiveHours").value(210.00))
				.andExpect(jsonPath("$.employments[0].positionCode").value("ADIUNKT"));
	}

	@Test
	void teacherWithoutEmploymentIsConflict() throws Exception {
		when(pensumService.recalculateTeacher(7L, 3L)).thenThrow(new ApplicationException(ErrorCode.CONFLICT,
				"Teacher 7 has no employment in academic year 2026/2027; the pensum was not calculated."));

		mockMvc.perform(post("/api/v1/teachers/7/pensums/recalculate").param("academicYearId", "3"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CONFLICT"));
	}

	@Test
	void getsSavedPensum() throws Exception {
		when(pensumService.getPensum(7L, 3L)).thenReturn(sample(true));

		mockMvc.perform(get("/api/v1/teachers/7/pensums").param("academicYearId", "3"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.academicYearLabel").value("2026/2027"))
				.andExpect(jsonPath("$.stale").value(true))
				.andExpect(jsonPath("$.calculatedAt").value("2026-12-07T17:00:00Z"));
	}

	@Test
	void pensumNotCalculatedIsNotFound() throws Exception {
		when(pensumService.getPensum(7L, 3L)).thenThrow(new ApplicationException(ErrorCode.NOT_FOUND,
				"The pensum of teacher 7 has not been calculated for academic year 2026/2027."));

		mockMvc.perform(get("/api/v1/teachers/7/pensums").param("academicYearId", "3"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"))
				.andExpect(jsonPath("$.detail").value(
						"The pensum of teacher 7 has not been calculated for academic year 2026/2027."));
	}

	@Test
	void missingOrMalformedAcademicYearIdIsBadRequest() throws Exception {
		mockMvc.perform(get("/api/v1/teachers/7/pensums"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
		mockMvc.perform(post("/api/v1/teachers/7/pensums/recalculate").param("academicYearId", "abc"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
	}

	private static TeacherPensumResponse sample(boolean stale) {
		return new TeacherPensumResponse(7L, 3L, "2026/2027",
				new BigDecimal("240.00"), new BigDecimal("30.00"), new BigDecimal("210.00"),
				Instant.parse("2026-12-07T17:00:00Z"), stale,
				List.of(new PensumEmploymentItem(12L, "ADIUNKT", "adiunkt", EmployeeGroup.RESEARCH_TEACHING,
						EmploymentType.PRIMARY, new BigDecimal("1.00"), LocalDate.of(2026, 10, 1),
						LocalDate.of(2027, 9, 30), new BigDecimal("240.00"), new BigDecimal("1.0000"),
						new BigDecimal("240.00"))),
				List.of());
	}
}
