package pl.pb.tas.teaching_allocation_system.services;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.CreateSpecializationRequest;
import pl.pb.tas.teaching_allocation_system.models.SpecializationResponse;
import pl.pb.tas.teaching_allocation_system.models.TeacherSpecializationItem;
import pl.pb.tas.teaching_allocation_system.models.TeacherSpecializationRequest;
import pl.pb.tas.teaching_allocation_system.models.UpdateSpecializationRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicDegree;
import pl.pb.tas.teaching_allocation_system.models.entities.Specialization;
import pl.pb.tas.teaching_allocation_system.models.entities.Teacher;
import pl.pb.tas.teaching_allocation_system.models.entities.TeacherSpecialization;
import pl.pb.tas.teaching_allocation_system.repositories.SpecializationRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherSpecializationRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
			ReflectionTestUtils.setField(s, "id", 1L);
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
	void rejectsDuplicateCodeWithConflict() {
		Specialization existing = specialization(1L, "AI", "Sztuczna inteligencja");
		when(specializationRepository.findByCodeIgnoreCase("ai")).thenReturn(Optional.of(existing));

		assertThatThrownBy(() -> service.createSpecialization(
				new CreateSpecializationRequest("ai", "Nowa", null)))
				.isInstanceOf(ApplicationException.class)
				.extracting("errorCode")
				.isEqualTo(ErrorCode.CONFLICT);

		Specialization other = specialization(2L, "DB", "Bazy danych");
		when(specializationRepository.findById(2L)).thenReturn(Optional.of(other));
		assertThatThrownBy(() -> service.updateSpecialization(
				2L, new UpdateSpecializationRequest("ai", "Bazy", null)))
				.isInstanceOf(ApplicationException.class)
				.extracting("errorCode")
				.isEqualTo(ErrorCode.CONFLICT);
	}

	@Test
	void replacesTeacherSpecializations() {
		Teacher teacher = new Teacher(new AcademicDegree("DR", "doktor", 20), "Jan", "Kowalski", "jan@pb.edu.pl");
		ReflectionTestUtils.setField(teacher, "id", 7L);
		Specialization ai = specialization(1L, "AI", "Sztuczna inteligencja");
		Specialization db = specialization(2L, "DB", "Bazy danych");

		when(teacherRepository.findById(7L)).thenReturn(Optional.of(teacher));
		when(specializationRepository.findById(1L)).thenReturn(Optional.of(ai));
		when(specializationRepository.findById(2L)).thenReturn(Optional.of(db));
		when(teacherSpecializationRepository.saveAllAndFlush(anyList())).thenAnswer(inv -> inv.getArgument(0));

		List<TeacherSpecializationItem> result = service.replaceTeacherSpecializations(7L, List.of(
				new TeacherSpecializationRequest(2L, (short) 2),
				new TeacherSpecializationRequest(1L, (short) 3)));

		verify(teacherSpecializationRepository).deleteByTeacherId(7L);
		verify(teacherSpecializationRepository).flush();
		assertThat(result).extracting(TeacherSpecializationItem::code).containsExactly("DB", "AI");
		assertThat(result).extracting(TeacherSpecializationItem::level).containsExactly((short) 2, (short) 3);
	}

	@Test
	void listsTeacherSpecializations() {
		Teacher teacher = new Teacher(new AcademicDegree("DR", "doktor", 20), "Jan", "Kowalski", "jan@pb.edu.pl");
		ReflectionTestUtils.setField(teacher, "id", 7L);
		Specialization ai = specialization(1L, "AI", "Sztuczna inteligencja");

		when(teacherRepository.existsById(7L)).thenReturn(true);
		when(teacherSpecializationRepository.findWithSpecializationByTeacherIdOrderBySpecializationNameAsc(7L))
				.thenReturn(List.of(new TeacherSpecialization(teacher, ai, (short) 3)));

		List<TeacherSpecializationItem> items = service.getTeacherSpecializations(7L);
		assertThat(items).containsExactly(new TeacherSpecializationItem(1L, "AI", "Sztuczna inteligencja", (short) 3));
	}

	private static Specialization specialization(Long id, String code, String name) {
		Specialization s = new Specialization(code, name);
		ReflectionTestUtils.setField(s, "id", id);
		return s;
	}
}
