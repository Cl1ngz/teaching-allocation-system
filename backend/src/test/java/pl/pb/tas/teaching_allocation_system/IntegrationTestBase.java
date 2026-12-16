package pl.pb.tas.teaching_allocation_system;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Shared base class for full-context integration tests (SF-51).
 *
 * <p>Provides a single shared PostgreSQL container (never stopped between test classes so
 * Spring's context cache can reuse the {@code ApplicationContext}) and a shared
 * {@link Clock} bean that defaults to {@link #DEFAULT_NOW} and can be adjusted per test
 * via {@link #setNow(Instant)}.</p>
 */
@SpringBootTest
@Import(SharedClockConfig.class)
@TestPropertySource(properties = {
		"spring.jpa.properties.hibernate.generate_statistics=true",
		"spring.flyway.locations=classpath:db/migration"
})
@Testcontainers(disabledWithoutDocker = true)
@Transactional
public abstract class IntegrationTestBase {

	public static final Instant DEFAULT_NOW = Instant.parse("2026-11-20T10:00:00Z");

	@ServiceConnection
	public static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:15-alpine");

	static final MutableClock CLOCK = new MutableClock(DEFAULT_NOW, ZoneOffset.UTC);

	@BeforeEach
	void resetClock() {
		CLOCK.setInstant(DEFAULT_NOW);
	}

	protected static void setNow(Instant instant) {
		CLOCK.setInstant(instant);
	}

	private static final class MutableClock extends Clock {

		private final AtomicReference<Instant> instant;
		private final ZoneId zone;

		private MutableClock(Instant initial, ZoneId zone) {
			this.instant = new AtomicReference<>(initial);
			this.zone = zone;
		}

		void setInstant(Instant now) {
			this.instant.set(now);
		}

		@Override
		public ZoneId getZone() {
			return zone;
		}

		@Override
		public Clock withZone(ZoneId zone) {
			return new MutableClock(instant.get(), zone);
		}

		@Override
		public Instant instant() {
			return instant.get();
		}
	}
}
