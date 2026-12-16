package pl.pb.tas.teaching_allocation_system.services;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import pl.pb.tas.teaching_allocation_system.models.AcademicDegreeResponse;
import pl.pb.tas.teaching_allocation_system.models.ClassTypeResponse;
import pl.pb.tas.teaching_allocation_system.models.DutyTypeResponse;
import pl.pb.tas.teaching_allocation_system.models.PositionResponse;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks the dictionaries against the real data from migrations V2 and V9 on PostgreSQL.
 * Requires Docker; without it the class is skipped. If a later migration changes the
 * dictionaries, update the expected values here.
 */
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class DictionaryServiceIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:15-alpine");

    @Autowired
    private DictionaryService service;

    @Test
    @DisplayName("4 academic degrees sorted by rankOrder")
    void academicDegrees() {
        assertThat(service.getAcademicDegrees())
                .extracting(AcademicDegreeResponse::code)
                .containsExactly("MGR", "DR", "DR_HAB", "PROF");
    }

    @Test
    @DisplayName("8 positions sorted by name")
    void positions() {
        assertThat(service.getPositions())
                .extracting(PositionResponse::name)
                .containsExactly("adiunkt", "asystent", "instruktor", "lektor",
                        "profesor", "profesor uczelni", "starszy wykładowca", "wykładowca");
    }

    @Test
    @DisplayName("6 duty types sorted by id")
    void dutyTypes() {
        assertThat(service.getDutyTypes())
                .extracting(DutyTypeResponse::code)
                .containsExactly("DEAN", "VICE_DEAN", "HEAD_OF_DEPARTMENT", "HEAD_OF_DIVISION",
                        "RESEARCH_PROJECT_LEADER", "OTHER_DUTY");
    }

    @Test
    @DisplayName("5 class types sorted by id")
    void classTypes() {
        assertThat(service.getClassTypes())
                .extracting(ClassTypeResponse::code)
                .containsExactly("LECTURE", "TUTORIAL", "LAB", "PROJECT", "SEMINAR");
    }
}
