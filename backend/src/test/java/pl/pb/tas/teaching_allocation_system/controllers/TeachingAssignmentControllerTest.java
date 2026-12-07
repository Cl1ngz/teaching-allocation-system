package pl.pb.tas.teaching_allocation_system.controllers;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.exceptions.GlobalExceptionHandler;
import pl.pb.tas.teaching_allocation_system.models.AssignmentItem;
import pl.pb.tas.teaching_allocation_system.models.CreateAssignmentRequest;
import pl.pb.tas.teaching_allocation_system.models.UpdateAssignmentRequest;
import pl.pb.tas.teaching_allocation_system.models.enums.AssignmentStatus;
import pl.pb.tas.teaching_allocation_system.security.SecurityConfig;
import pl.pb.tas.teaching_allocation_system.services.TeachingAssignmentService;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TeachingAssignmentController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class TeachingAssignmentControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private TeachingAssignmentService assignmentService;

	@Test
	void createsAssignmentWithLocationHeader() throws Exception {
		when(assignmentService.createAssignment(eq(11L), any(CreateAssignmentRequest.class)))
				.thenReturn(item(15L, AssignmentStatus.DRAFT));

		mockMvc.perform(post("/api/v1/class-groups/11/assignments")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{ "teacherId": 7, "sharePercent": 50.00 }
								"""))
				.andExpect(status().isCreated())
				.andExpect(header().string("Location", "/api/v1/assignments/15"))
				.andExpect(jsonPath("$.assignedHours").value(15.00))
				.andExpect(jsonPath("$.status").value("DRAFT"));
	}

	@Test
	void rejectsShareOutsideZeroToHundred() throws Exception {
		for (String share : List.of("0", "100.01", "-5")) {
			mockMvc.perform(post("/api/v1/class-groups/11/assignments")
							.contentType(MediaType.APPLICATION_JSON)
							.content("""
									{ "teacherId": 7, "sharePercent": %s }
									""".formatted(share)))
					.andExpect(status().isBadRequest())
					.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
					.andExpect(jsonPath("$.errors[0].field").value("sharePercent"));
		}
	}

	@Test
	void businessRuleViolationIsConflict() throws Exception {
		when(assignmentService.createAssignment(eq(11L), any(CreateAssignmentRequest.class)))
				.thenThrow(new ApplicationException(ErrorCode.CONFLICT,
						"The shares of the group would sum to 110%; the limit is 100%."));

		mockMvc.perform(post("/api/v1/class-groups/11/assignments")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{ "teacherId": 7, "sharePercent": 60 }
								"""))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CONFLICT"))
				.andExpect(jsonPath("$.detail").value("The shares of the group would sum to 110%; the limit is 100%."));
	}

	@Test
	void sameTeacherTwiceIsConflictFromUniqueIndex() throws Exception {
		when(assignmentService.createAssignment(eq(11L), any(CreateAssignmentRequest.class)))
				.thenThrow(new DataIntegrityViolationException(
						"duplicate key value violates unique constraint \"ux_teaching_assignments_active\""));

		mockMvc.perform(post("/api/v1/class-groups/11/assignments")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{ "teacherId": 7, "sharePercent": 20 }
								"""))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CONFLICT"))
				// The database message never reaches the client.
				.andExpect(jsonPath("$.detail").value(ErrorCode.CONFLICT.getDefaultMessage()));
	}

	@Test
	void concurrentModificationIsConflict() throws Exception {
		when(assignmentService.updateAssignment(eq(15L), any(UpdateAssignmentRequest.class)))
				.thenThrow(new OptimisticLockingFailureException("Row was updated or deleted by another transaction"));

		mockMvc.perform(patch("/api/v1/assignments/15")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{ "sharePercent": 30, "version": 0 }
								"""))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CONFLICT"));
	}

	@Test
	void patchRequiresVersion() throws Exception {
		mockMvc.perform(patch("/api/v1/assignments/15")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{ "sharePercent": 30 }
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.errors[0].field").value("version"));
	}

	@Test
	void cancelsAndApproves() throws Exception {
		when(assignmentService.cancelAssignment(15L)).thenReturn(item(15L, AssignmentStatus.CANCELLED));
		when(assignmentService.approveGroup(11L)).thenReturn(List.of(item(16L, AssignmentStatus.APPROVED)));

		mockMvc.perform(post("/api/v1/assignments/15/cancel"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"));
		mockMvc.perform(post("/api/v1/class-groups/11/assignments/approve"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].status").value("APPROVED"));
	}

	@Test
	void unknownGroupOrAssignmentIsNotFound() throws Exception {
		when(assignmentService.getGroupAssignments(99L))
				.thenThrow(new ApplicationException(ErrorCode.NOT_FOUND, "Class group 99 does not exist."));
		when(assignmentService.getAssignment(99L))
				.thenThrow(new ApplicationException(ErrorCode.NOT_FOUND, "Assignment 99 does not exist."));

		mockMvc.perform(get("/api/v1/class-groups/99/assignments"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
		mockMvc.perform(get("/api/v1/assignments/99"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

	@Test
	void listsTeacherAssignmentsInSemester() throws Exception {
		when(assignmentService.getTeacherAssignments(7L, 1L)).thenReturn(List.of(item(15L, AssignmentStatus.DRAFT)));

		mockMvc.perform(get("/api/v1/teachers/7/assignments").param("semesterId", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].courseCode").value("INF-BD"))
				.andExpect(jsonPath("$[0].groupHours").value(30.00));
		mockMvc.perform(get("/api/v1/teachers/7/assignments"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
	}

	private static AssignmentItem item(Long id, AssignmentStatus status) {
		return new AssignmentItem(id, 11L, 7L, "Jan", "Kowalski", 3L, "INF-BD", "Bazy danych",
				"LAB", "laboratorium", "L1", new BigDecimal("30.00"), new BigDecimal("50.00"),
				new BigDecimal("15.00"), status, 0L);
	}
}
