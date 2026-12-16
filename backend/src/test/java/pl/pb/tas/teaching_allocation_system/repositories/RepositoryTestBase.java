package pl.pb.tas.teaching_allocation_system.repositories;

import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import pl.pb.tas.teaching_allocation_system.IntegrationTestBase;

/**
 * Shared base class for JPA repository slice tests ({@link DataJpaTest}) against
 * the single shared PostgreSQL container from {@link IntegrationTestBase} (SF-51).
 */
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
		"spring.jpa.properties.hibernate.generate_statistics=true",
		"spring.flyway.locations=classpath:db/migration"
})
@Testcontainers(disabledWithoutDocker = true)
public abstract class RepositoryTestBase {

	@ServiceConnection
	static final PostgreSQLContainer POSTGRES = IntegrationTestBase.POSTGRES;
}
