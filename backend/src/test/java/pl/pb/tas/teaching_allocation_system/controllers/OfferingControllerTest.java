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
import pl.pb.tas.teaching_allocation_system.models.CreateOfferingRequest;
import pl.pb.tas.teaching_allocation_system.models.OfferingListItem;
import pl.pb.tas.teaching_allocation_system.models.UpdateOfferingStatusRequest;
import pl.pb.tas.teaching_allocation_system.models.enums.OfferingStatus;
import pl.pb.tas.teaching_allocation_system.security.SecurityConfig;
import pl.pb.tas.teaching_allocation_system.services.OfferingService;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OfferingController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class OfferingControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private OfferingService offeringService;

	private static OfferingListItem offering() {
		return new OfferingListItem(3L, 1L, 7L, "INF-101", "Algorytmy i struktury danych",
				OfferingStatus.PLANNED, 0, 0, new BigDecimal("0.00"), new BigDecimal("0.00"), 0L);
	}

	@Test
	void createsOfferingWithLocationHeader() throws Exception {
		when(offeringService.createOffering(eq(1L), any()))
				.thenReturn(offering());

		mockMvc.perform(post("/api/v1/semesters/1/offerings")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"courseId\": 7}"))
				.andExpect(status().isCreated())
				.andExpect(header().string("Location", "/api/v1/offerings/3"))
				.andExpect(jsonPath("$.id").value(3))
				.andExpect(jsonPath("$.courseCode").value("INF-101"))
				.andExpect(jsonPath("$.status").value("PLANNED"))
				.andExpect(jsonPath("$.groupCount").value(0));
	}

	@Test
	void rejectsOfferingWithoutCourseId() throws Exception {
		mockMvc.perform(post("/api/v1/semesters/1/offerings")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.errors[0].field").value("courseId"));
	}

	@Test
	void listsOfferingsWithFilters() throws Exception {
		when(offeringService.getOfferings(1L, 5L, OfferingStatus.OPEN))
				.thenReturn(List.of(offering()));

		mockMvc.perform(get("/api/v1/semesters/1/offerings")
						.param("unitId", "5")
						.param("status", "OPEN"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").value(3))
				.andExpect(jsonPath("$[0].courseName").value("Algorytmy i struktury danych"))
				.andExpect(jsonPath("$[0].assignedHours").value(0.00))
				.andExpect(jsonPath("$[0].totalHours").value(0.00));
	}

	@Test
	void rejectsUnknownStatusFilterValue() throws Exception {
		mockMvc.perform(get("/api/v1/semesters/1/offerings").param("status", "CANCELLED"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
	}

	@Test
	void changesStatusOneStep() throws Exception {
		OfferingListItem open = new OfferingListItem(3L, 1L, 7L, "INF-101", "Algorytmy i struktury danych",
				OfferingStatus.OPEN, 0, 0, new BigDecimal("0.00"), new BigDecimal("0.00"), 1L);
		when(offeringService.updateStatus(eq(3L), any())).thenReturn(open);

		mockMvc.perform(patch("/api/v1/offerings/3")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"status\": \"OPEN\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("OPEN"))
				.andExpect(jsonPath("$.version").value(1));
	}

	@Test
	void rejectsJumpingOverAStatusStepAsConflict() throws Exception {
		when(offeringService.updateStatus(eq(3L), any()))
				.thenThrow(new ApplicationException(ErrorCode.CONFLICT,
						"Offering 3 cannot move from PLANNED to CLOSED; the status changes one step at a time "
								+ "(PLANNED <-> OPEN <-> CLOSED)."));

		mockMvc.perform(patch("/api/v1/offerings/3")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"status\": \"CLOSED\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CONFLICT"));
	}

	@Test
	void getsOneOffering() throws Exception {
		OfferingListItem offering = new OfferingListItem(3L, 1L, 7L, "INF-101", "Algorytmy i struktury danych",
				OfferingStatus.OPEN, 2, 1, new BigDecimal("30.00"), new BigDecimal("60.00"), 1L);
		when(offeringService.getOffering(3L)).thenReturn(offering);
		when(offeringService.getOffering(4L))
				.thenThrow(new ApplicationException(ErrorCode.NOT_FOUND, "Offering 4 does not exist."));

		mockMvc.perform(get("/api/v1/offerings/3"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(3))
				.andExpect(jsonPath("$.groupCount").value(2));
		mockMvc.perform(get("/api/v1/offerings/4"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

	@Test
	void rejectsSameStatusAsConflict() throws Exception {
		when(offeringService.updateStatus(eq(3L), any()))
				.thenThrow(new ApplicationException(ErrorCode.CONFLICT,
						"Offering 3 is already PLANNED."));

		mockMvc.perform(patch("/api/v1/offerings/3")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"status\": \"PLANNED\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CONFLICT"))
				.andExpect(jsonPath("$.detail").value("Offering 3 is already PLANNED."));
	}

	@Test
	void rejectsMissingStatusInBody() throws Exception {
		mockMvc.perform(patch("/api/v1/offerings/3")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[0].field").value("status"));
	}
}
