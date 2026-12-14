package pl.pb.tas.teaching_allocation_system.services;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.TeacherDetail;
import pl.pb.tas.teaching_allocation_system.models.UpdateTeacherRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicDegree;
import pl.pb.tas.teaching_allocation_system.models.entities.Teacher;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicDegreeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.EmploymentRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherSpecializationRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static pl.pb.tas.teaching_allocation_system.TestHelper.setId;

class TeacherServiceTest {

	private static final Clock FIXED_CLOCK =
			Clock.fixed(Instant.parse("2026-11-20T10:00:00Z"), ZoneOffset.UTC);

	private final TeacherRepository repository = mock(TeacherRepository.class);
	private final AcademicDegreeRepository degreeRepository = mock(AcademicDegreeRepository.class);
	private final EmploymentRepository employmentRepository = mock(EmploymentRepository.class);
	private final TeacherSpecializationRepository specializationRepository = mock(TeacherSpecializationRepository.class);
	private final TeacherService service = new TeacherService(
			repository, degreeRepository, employmentRepository, specializationRepository, FIXED_CLOCK);

	@Test
	void updatesAndTogglesActive() {
		AcademicDegree dr = degree(2L, "DR", "doktor", 20);
		AcademicDegree drHab = degree(3L, "DR_HAB", "doktor habilitowany", 30);
		Teacher teacher = new Teacher(dr, "Jan", "Kowalski", "jan@pb.edu.pl");
		setId(teacher, 7L);

		when(repository.findWithDegreeById(7L)).thenReturn(Optional.of(teacher));
		when(degreeRepository.findById(3L)).thenReturn(Optional.of(drHab));
		when(repository.findByEmailIgnoreCase("jan.nowak@pb.edu.pl")).thenReturn(Optional.empty());
		when(repository.saveAndFlush(any(Teacher.class))).thenAnswer(inv -> inv.getArgument(0));
		when(employmentRepository.findByTeacherIdOrderByValidFromDesc(7L)).thenReturn(List.of());

		TeacherDetail updated = service.updateTeacher(
				7L, new UpdateTeacherRequest("Jan", "Nowak", "JAN.NOWAK@pb.edu.pl", 3L, null));
		assertThat(updated.lastName()).isEqualTo("Nowak");
		assertThat(updated.email()).isEqualTo("jan.nowak@pb.edu.pl");
		assertThat(updated.degreeCode()).isEqualTo("DR_HAB");

		TeacherDetail deactivated = service.setActive(7L, false);
		assertThat(deactivated.active()).isFalse();

		assertThatThrownBy(() -> service.setActive(7L, false))
				.isInstanceOf(ApplicationException.class)
				.extracting("errorCode")
				.isEqualTo(ErrorCode.CONFLICT);

		TeacherDetail activated = service.setActive(7L, true);
		assertThat(activated.active()).isTrue();
	}

	private static AcademicDegree degree(Long id, String code, String name, int rank) {
		AcademicDegree d = new AcademicDegree(code, name, rank);
		setId(d, id);
		return d;
	}
}
