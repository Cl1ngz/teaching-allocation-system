package pl.pb.tas.teaching_allocation_system.services;

import java.time.Clock;
import java.time.Instant;

import org.springframework.boot.health.actuate.endpoint.HealthEndpoint;
import org.springframework.stereotype.Service;

import pl.pb.tas.teaching_allocation_system.models.HealthResponse;

@Service
public class HealthCheckService {

	private final HealthEndpoint healthEndpoint;
	private final Clock clock;

	public HealthCheckService(HealthEndpoint healthEndpoint, Clock clock) {
		this.healthEndpoint = healthEndpoint;
		this.clock = clock;
	}

	public HealthResponse getHealth() {
		String status = healthEndpoint.health().getStatus().getCode();
		return new HealthResponse(status, Instant.now(clock));
	}
}
