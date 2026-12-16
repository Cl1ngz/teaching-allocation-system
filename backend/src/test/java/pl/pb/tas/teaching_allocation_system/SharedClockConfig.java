package pl.pb.tas.teaching_allocation_system;

import java.time.Clock;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Provides the shared mutable {@link Clock} bean for {@link IntegrationTestBase}.
 */
@TestConfiguration
public class SharedClockConfig {

	@Bean
	@Primary
	Clock testClock() {
		return IntegrationTestBase.CLOCK;
	}
}
