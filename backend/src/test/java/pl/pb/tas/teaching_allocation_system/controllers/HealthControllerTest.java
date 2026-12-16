package pl.pb.tas.teaching_allocation_system.controllers;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import pl.pb.tas.teaching_allocation_system.exceptions.GlobalExceptionHandler;
import pl.pb.tas.teaching_allocation_system.models.HealthResponse;
import pl.pb.tas.teaching_allocation_system.security.SecurityConfig;
import pl.pb.tas.teaching_allocation_system.services.HealthCheckService;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(HealthController.class)
@Import({SecurityConfig.class, GlobalExceptionHandler.class})
class HealthControllerTest {

	private static final Instant FIXED_NOW = Instant.parse("2026-11-25T16:30:00Z");

	@Autowired
	private MockMvc mockMvc;

	@MockitoBean
	private HealthCheckService healthCheckService;

	@Test
	void returns200WhenServiceIsUp() throws Exception {
		when(healthCheckService.getHealth()).thenReturn(new HealthResponse("UP", FIXED_NOW));

		mockMvc.perform(get("/api/v1/health"))
				.andExpect(status().isOk())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andExpect(jsonPath("$.status").value("UP"))
				.andExpect(jsonPath("$.timestamp").value("2026-11-25T16:30:00Z"));
	}

	@Test
	void returns503WhenServiceIsDown() throws Exception {
		when(healthCheckService.getHealth()).thenReturn(new HealthResponse("DOWN", FIXED_NOW));

		mockMvc.perform(get("/api/v1/health"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andExpect(jsonPath("$.status").value("DOWN"))
				.andExpect(jsonPath("$.timestamp").value("2026-11-25T16:30:00Z"));
	}
}
