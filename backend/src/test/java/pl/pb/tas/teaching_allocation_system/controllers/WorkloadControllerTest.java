package pl.pb.tas.teaching_allocation_system.controllers;

import java.math.BigDecimal;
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
import pl.pb.tas.teaching_allocation_system.models.PageResponse;
import pl.pb.tas.teaching_allocation_system.models.TeacherWorkloadListItem;
import pl.pb.tas.teaching_allocation_system.models.TeacherWorkloadResponse;
import pl.pb.tas.teaching_allocation_system.models.WorkloadHours;
import pl.pb.tas.teaching_allocation_system.models.WorkloadSummary;
import pl.pb.tas.teaching_allocation_system.models.enums.WorkloadStatus;
import pl.pb.tas.teaching_allocation_system.models.enums.WorkloadVariant;
import pl.pb.tas.teaching_allocation_system.security.SecurityConfig;
import pl.pb.tas.teaching_allocation_system.services.WorkloadService;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(WorkloadController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class WorkloadControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private WorkloadService workloadService;

	@Test
	void returnsTeacherWorkload() throws Exception {
		when(workloadService.getTeacherWorkload(7L, 1L)).thenReturn(new TeacherWorkloadResponse(
				7L, "Jan", "Kowalski", true, 3L, "Wydzial", 1L, "2026/2027", new BigDecimal("240.00"), null,
				summary(WorkloadStatus.UNDER), summary(WorkloadStatus.OVER), List.of()));

		mockMvc.perform(get("/api/v1/teachers/7/workload").param("academicYearId", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.approved.status").value("UNDER"))
				.andExpect(jsonPath("$.planned.status").value("OVER"))
				.andExpect(jsonPath("$.planned.weightedHours.year").value(22.50))
				.andExpect(jsonPath("$.effectivePensumHours").value(240.00));
	}

	@Test
	void teacherWorkloadErrors() throws Exception {
		when(workloadService.getTeacherWorkload(99L, 1L))
				.thenThrow(new ApplicationException(ErrorCode.NOT_FOUND, "Teacher 99 does not exist."));

		mockMvc.perform(get("/api/v1/teachers/99/workload").param("academicYearId", "1"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
		mockMvc.perform(get("/api/v1/teachers/7/workload"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
	}

	@Test
	void listsYearWorkloadsWithFilters() throws Exception {
		TeacherWorkloadListItem item = new TeacherWorkloadListItem(7L, "Jan", "Kowalski", true, 3L, "Wydzial",
				new BigDecimal("20.00"), null, summary(WorkloadStatus.OVER), summary(WorkloadStatus.OVER));
		when(workloadService.getYearWorkloads(1L, 3L, WorkloadStatus.OVER, WorkloadVariant.APPROVED, 0, 20))
				.thenReturn(new PageResponse<>(List.of(item), 0, 20, 1, 1));

		mockMvc.perform(get("/api/v1/academic-years/1/workloads")
						.param("unitId", "3").param("status", "OVER").param("variant", "APPROVED").param("size", "20"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].approved.status").value("OVER"))
				.andExpect(jsonPath("$.totalElements").value(1));
	}

	@Test
	void listPassesMissingFiltersAsNull() throws Exception {
		when(workloadService.getYearWorkloads(1L, null, null, null, 0, null))
				.thenReturn(new PageResponse<>(List.of(), 0, 20, 0, 0));

		mockMvc.perform(get("/api/v1/academic-years/1/workloads"))
				.andExpect(status().isOk());
		verify(workloadService).getYearWorkloads(eq(1L), isNull(), isNull(), isNull(),
				eq(0), isNull());
	}

	@Test
	void unknownStatusOrVariantIsBadRequest() throws Exception {
		mockMvc.perform(get("/api/v1/academic-years/1/workloads").param("status", "TOO_MUCH"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
		mockMvc.perform(get("/api/v1/academic-years/1/workloads").param("variant", "EVERYTHING"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
	}

	@Test
	void pagingErrorsAndUnknownYear() throws Exception {
		when(workloadService.getYearWorkloads(1L, null, null, null, 0, 500))
				.thenThrow(ApplicationException.invalidField("size", "Range", "size must be between 1 and 100"));
		when(workloadService.getYearWorkloads(99L, null, null, null, 0, null))
				.thenThrow(new ApplicationException(ErrorCode.NOT_FOUND, "Academic year 99 does not exist."));

		mockMvc.perform(get("/api/v1/academic-years/1/workloads").param("size", "500"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.errors[0].field").value("size"));
		mockMvc.perform(get("/api/v1/academic-years/99/workloads"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

	private static WorkloadSummary summary(WorkloadStatus status) {
		WorkloadHours hours = new WorkloadHours(new BigDecimal("15.00"), BigDecimal.ZERO, new BigDecimal("15.00"));
		WorkloadHours weighted = new WorkloadHours(new BigDecimal("22.50"), BigDecimal.ZERO, new BigDecimal("22.50"));
		return new WorkloadSummary(hours, weighted, new BigDecimal("2.50"), status);
	}
}
