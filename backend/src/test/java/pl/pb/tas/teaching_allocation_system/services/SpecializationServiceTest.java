package pl.pb.tas.teaching_allocation_system.services;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.CreateSpecializationRequest;
import pl.pb.tas.teaching_allocation_system.models.SpecializationResponse;
import pl.pb.tas.teaching_allocation_system.models.UpdateSpecializationRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.Specialization;
import pl.pb.tas.teaching_allocation_system.repositories.SpecializationRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherSpecializationRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static pl.pb.tas.teaching_allocation_system.TestHelper.setId;

class SpecializationServiceTest {

	private final SpecializationRepository specializationRepository = mock(SpecializationRepository.class);
	private final TeacherRepository teacherRepository = mock(TeacherRepository.class);
	private final TeacherSpecializationRepository teacherSpecializationRepository =
			mock(TeacherSpecializationRepository.class);
	private final SpecializationService service = new SpecializationService(
			specializationRepository, teacherRepository, teacherSpecializationRepository);

	@Test
	void listsAndCreatesSpecialization() {
		Specialization ai = specialization(1L, "AI", "Sztuczna inteligencja");
		when(specializationRepository.findAll(any(Sort.class))).thenReturn(List.of(ai));
		when(specializationRepository.findByCodeIgnoreCase("AI")).thenReturn(Optional.empty());
		when(specializationRepository.saveAndFlush(any(Specialization.class))).thenAnswer(inv -> {
			Specialization s = inv.getArgument(0);
			setId(s, 1L);
			return s;
		});

		assertThat(service.getSpecializations()).hasSize(1);
		SpecializationResponse created = service.createSpecialization(
				new CreateSpecializationRequest(" AI ", " Sztuczna inteligencja ", "  Opis "));
		assertThat(created.id()).isEqualTo(1L);
		assertThat(created.code()).isEqualTo("AI");
		assertThat(created.description()).isEqualTo("Opis");
	}

	@Test
	void updateRejectsCodeOfAnotherSpecialization() {
		Specialization existing = specialization(1L, "AI", "Sztuczna inteligencja");
		when(specializationRepository.findByCodeIgnoreCase("ai")).thenReturn(Optional.of(existing));

		Specialization other = specialization(2L, "DB", "Bazy danych");
		when(specializationRepository.findById(2L)).thenReturn(Optional.of(other));
		assertThatThrownBy(() -> service.updateSpecialization(
				2L, new UpdateSpecializationRequest("ai", "Bazy", null)))
				.isInstanceOf(ApplicationException.class)
				.extracting("errorCode")
				.isEqualTo(ErrorCode.CONFLICT);
	}

	private static Specialization specialization(Long id, String code, String name) {
		Specialization s = new Specialization(code, name);
		setId(s, id);
		return s;
	}
}
