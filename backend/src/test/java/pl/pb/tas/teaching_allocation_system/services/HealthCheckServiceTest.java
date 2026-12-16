package pl.pb.tas.teaching_allocation_system.services;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;
import org.springframework.boot.health.actuate.endpoint.IndicatedHealthDescriptor;
import org.springframework.boot.health.contributor.Status;

import pl.pb.tas.teaching_allocation_system.models.HealthResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HealthCheckServiceTest {

	private static final Instant FIXED_NOW = Instant.parse("2026-11-25T16:30:00Z");

	@Mock
	private HealthEndpoint healthEndpoint;

	private HealthCheckService healthCheckService;

	@BeforeEach
	void setUp() {
		healthCheckService = new HealthCheckService(healthEndpoint, Clock.fixed(FIXED_NOW, ZoneOffset.UTC));
	}

	@Test
	void returnsUpStatusFromActuatorHealthEndpoint() {
		IndicatedHealthDescriptor descriptor = mock(IndicatedHealthDescriptor.class);
		when(descriptor.getStatus()).thenReturn(Status.UP);
		when(healthEndpoint.health()).thenReturn(descriptor);

		HealthResponse response = healthCheckService.getHealth();

		assertThat(response.status()).isEqualTo("UP");
		assertThat(response.timestamp()).isEqualTo(FIXED_NOW);
	}

	@Test
	void returnsDownStatusWhenActuatorReportsDown() {
		IndicatedHealthDescriptor descriptor = mock(IndicatedHealthDescriptor.class);
		when(descriptor.getStatus()).thenReturn(Status.DOWN);
		when(healthEndpoint.health()).thenReturn(descriptor);

		HealthResponse response = healthCheckService.getHealth();

		assertThat(response.status()).isEqualTo("DOWN");
		assertThat(response.timestamp()).isEqualTo(FIXED_NOW);
	}
}
