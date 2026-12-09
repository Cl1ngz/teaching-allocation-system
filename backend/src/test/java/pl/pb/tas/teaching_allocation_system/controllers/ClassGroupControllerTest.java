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
import pl.pb.tas.teaching_allocation_system.models.ClassGroupListItem;
import pl.pb.tas.teaching_allocation_system.security.SecurityConfig;
import pl.pb.tas.teaching_allocation_system.services.ClassGroupService;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ClassGroupController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class ClassGroupControllerTest {

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private ClassGroupService classGroupService;

	private static ClassGroupListItem group(String groupCode) {
		return new ClassGroupListItem(11L, 3L, 3L, "LAB", groupCode, new BigDecimal("30.00"), 24,
				new BigDecimal("0.00"), new BigDecimal("30.00"), 0L);
	}

	@Test
	void createsGroupWithLocationHeader() throws Exception {
		when(classGroupService.createGroup(eq(3L), any())).thenReturn(group("L1"));

		mockMvc.perform(post("/api/v1/offerings/3/groups")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"classTypeId\": 3, \"groupCode\": \"L1\", \"studentCount\": 24}"))
				.andExpect(status().isCreated())
				.andExpect(header().string("Location", "/api/v1/class-groups/11"))
				.andExpect(jsonPath("$.groupCode").value("L1"))
				.andExpect(jsonPath("$.classTypeCode").value("LAB"))
				.andExpect(jsonPath("$.hours").value(30.00))
				.andExpect(jsonPath("$.allocationPercent").value(0.00));
	}

	@Test
	void rejectsGroupWithoutGroupCode() throws Exception {
		mockMvc.perform(post("/api/v1/offerings/3/groups")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"classTypeId\": 3}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.errors[0].field").value("groupCode"));
	}

	@Test
	void rejectsNegativeStudentCount() throws Exception {
		mockMvc.perform(post("/api/v1/offerings/3/groups")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"classTypeId\": 3, \"groupCode\": \"L1\", \"studentCount\": -1}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[0].field").value("studentCount"));
	}

	@Test
	void generatesGroups() throws Exception {
		when(classGroupService.generateGroups(eq(3L), any()))
				.thenReturn(List.of(group("L1"), group("L2")));

		mockMvc.perform(post("/api/v1/offerings/3/groups/generate")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"classTypeId\": 3, \"count\": 2, \"codePrefix\": \"L\"}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.length()").value(2))
				.andExpect(jsonPath("$[0].groupCode").value("L1"))
				.andExpect(jsonPath("$[1].groupCode").value("L2"));
	}

	@Test
	void rejectsGenerateWithCountBelowOne() throws Exception {
		mockMvc.perform(post("/api/v1/offerings/3/groups/generate")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"classTypeId\": 3, \"count\": 0, \"codePrefix\": \"L\"}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[0].field").value("count"));
	}

	@Test
	void listsGroupsOfAnOffering() throws Exception {
		when(classGroupService.getGroups(3L)).thenReturn(List.of(group("L1")));

		mockMvc.perform(get("/api/v1/offerings/3/groups"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].groupCode").value("L1"))
				.andExpect(jsonPath("$[0].unallocatedHours").value(30.00));
	}

	@Test
	void getsOneGroup() throws Exception {
		when(classGroupService.getGroup(11L)).thenReturn(group("L1"));
		when(classGroupService.getGroup(12L))
				.thenThrow(new ApplicationException(ErrorCode.NOT_FOUND, "Class group 12 does not exist."));

		mockMvc.perform(get("/api/v1/class-groups/11"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.groupCode").value("L1"))
				.andExpect(jsonPath("$.version").value(0));
		mockMvc.perform(get("/api/v1/class-groups/12"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

	@Test
	void updatesGroup() throws Exception {
		when(classGroupService.updateGroup(eq(11L), any()))
				.thenReturn(new ClassGroupListItem(11L, 3L, 3L, "LAB", "L1", new BigDecimal("15.00"), 30,
						new BigDecimal("0.00"), new BigDecimal("15.00"), 1L));

		mockMvc.perform(put("/api/v1/class-groups/11")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"version\": 0, \"hours\": 15.00, \"studentCount\": 30}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.hours").value(15.00))
				.andExpect(jsonPath("$.studentCount").value(30))
				.andExpect(jsonPath("$.version").value(1));
	}

	@Test
	void rejectsUpdateWithNegativeHours() throws Exception {
		mockMvc.perform(put("/api/v1/class-groups/11")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"version\": 0, \"hours\": -5.0}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[0].field").value("hours"));
	}

	@Test
	void rejectsStaleGroupVersionAsConflict() throws Exception {
		when(classGroupService.updateGroup(eq(11L), any()))
				.thenThrow(new ApplicationException(ErrorCode.CONFLICT,
						"The class group was changed by someone else. Reload it and try again."));

		mockMvc.perform(put("/api/v1/class-groups/11")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"version\": 0, \"hours\": 15.00}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CONFLICT"));
	}
}
