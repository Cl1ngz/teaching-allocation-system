package pl.pb.tas.teaching_allocation_system.controllers;

import java.math.BigDecimal;
import java.time.LocalDate;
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
import pl.pb.tas.teaching_allocation_system.models.CreateEmploymentRequest;
import pl.pb.tas.teaching_allocation_system.models.EndEmploymentRequest;
import pl.pb.tas.teaching_allocation_system.models.TeacherEmploymentItem;
import pl.pb.tas.teaching_allocation_system.models.UpdateEmploymentRequest;
import pl.pb.tas.teaching_allocation_system.models.enums.EmployeeGroup;
import pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType;
import pl.pb.tas.teaching_allocation_system.security.SecurityConfig;
import pl.pb.tas.teaching_allocation_system.services.EmploymentService;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(EmploymentController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class EmploymentControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private EmploymentService employmentService;

	@Test
	void listsTeacherEmployments() throws Exception {
		TeacherEmploymentItem item = sampleItem(10L, null, true);
		when(employmentService.getTeacherEmployments(7L)).thenReturn(List.of(item));

		mockMvc.perform(get("/api/v1/teachers/7/employments"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").value(10))
				.andExpect(jsonPath("$[0].positionCode").value("ADIUNKT"));
	}

	@Test
	void getsEmploymentByIdAndReturnsNotFound() throws Exception {
		when(employmentService.getEmployment(10L)).thenReturn(sampleItem(10L, null, true));
		when(employmentService.getEmployment(99L))
				.thenThrow(new ApplicationException(ErrorCode.NOT_FOUND, "Employment 99 does not exist."));
		mockMvc.perform(get("/api/v1/employments/10"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(10))
				.andExpect(jsonPath("$.positionCode").value("ADIUNKT"));
		mockMvc.perform(get("/api/v1/employments/99"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}
	@Test
	void createsEmploymentWithLocationHeader() throws Exception {
		when(employmentService.createEmployment(eq(7L), any(CreateEmploymentRequest.class)))
				.thenReturn(sampleItem(15L, null, true));

		mockMvc.perform(post("/api/v1/teachers/7/employments")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "unitId": 3,
								  "positionId": 4,
								  "employeeGroup": "RESEARCH_TEACHING",
								  "employmentType": "PRIMARY",
								  "fte": 1.00,
								  "validFrom": "2026-10-01"
								}
								"""))
				.andExpect(status().isCreated())
				.andExpect(header().string("Location", "/api/v1/employments/15"))
				.andExpect(jsonPath("$.id").value(15));
	}

	@Test
	void rejectsOutOfRangeFte() throws Exception {
		for (String badFte : List.of("0", "1.2")) {
			mockMvc.perform(post("/api/v1/teachers/7/employments")
							.contentType(MediaType.APPLICATION_JSON)
							.content("""
									{
									  "unitId": 3,
									  "positionId": 4,
									  "employeeGroup": "RESEARCH_TEACHING",
									  "employmentType": "PRIMARY",
									  "fte": %s,
									  "validFrom": "2026-10-01"
									}
									""".formatted(badFte)))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
					.andExpect(jsonPath("$.errors[0].field").value("fte"));
		}
	}

	@Test
	void updatesAndEndsEmployment() throws Exception {
		when(employmentService.updateEmployment(eq(10L), any(UpdateEmploymentRequest.class)))
				.thenReturn(sampleItem(10L, null, true));
		when(employmentService.endEmployment(eq(10L), any(EndEmploymentRequest.class)))
				.thenReturn(sampleItem(10L, LocalDate.of(2026, 11, 19), false));

		mockMvc.perform(put("/api/v1/employments/10")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "unitId": 3,
								  "positionId": 4,
								  "employeeGroup": "RESEARCH_TEACHING",
								  "employmentType": "PRIMARY",
								  "fte": 1.00,
								  "validFrom": "2026-10-01"
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(10));

		mockMvc.perform(post("/api/v1/employments/10/end")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "validTo": "2026-11-19"
								}
								"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.validTo").value("2026-11-19"))
				.andExpect(jsonPath("$.current").value(false));
	}

	@Test
	void returnsConflictOnOverlappingPrimaryAndMethodNotAllowedOnDelete() throws Exception {
		when(employmentService.createEmployment(eq(7L), any(CreateEmploymentRequest.class)))
				.thenThrow(new ApplicationException(
						ErrorCode.CONFLICT, "Teacher already has a PRIMARY employment in an overlapping period."));

		mockMvc.perform(post("/api/v1/teachers/7/employments")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "unitId": 3,
								  "positionId": 4,
								  "employeeGroup": "RESEARCH_TEACHING",
								  "employmentType": "PRIMARY",
								  "fte": 1.00,
								  "validFrom": "2026-10-01"
								}
								"""))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CONFLICT"));

		mockMvc.perform(delete("/api/v1/employments/10"))
				.andExpect(status().isMethodNotAllowed())
				.andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
	}

	private static TeacherEmploymentItem sampleItem(Long id, LocalDate validTo, boolean current) {
		return new TeacherEmploymentItem(
				id, 3L, "Katedra", 4L, "ADIUNKT", "adiunkt",
				EmployeeGroup.RESEARCH_TEACHING, EmploymentType.PRIMARY,
				new BigDecimal("1.00"), LocalDate.of(2026, 10, 1), validTo, current);
	}
}
