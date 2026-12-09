package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.CreateStudyProgramRequest;
import pl.pb.tas.teaching_allocation_system.models.ProgramCourseRequest;
import pl.pb.tas.teaching_allocation_system.models.StudyProgramCourseItem;
import pl.pb.tas.teaching_allocation_system.models.StudyProgramCoursesResponse;
import pl.pb.tas.teaching_allocation_system.models.StudyProgramDetail;
import pl.pb.tas.teaching_allocation_system.models.UpdateStudyProgramCoursesRequest;
import pl.pb.tas.teaching_allocation_system.models.UpdateStudyProgramRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.Course;
import pl.pb.tas.teaching_allocation_system.models.entities.CourseProgram;
import pl.pb.tas.teaching_allocation_system.models.entities.OrganizationalUnit;
import pl.pb.tas.teaching_allocation_system.models.entities.StudyProgram;
import pl.pb.tas.teaching_allocation_system.models.enums.StudyLevel;
import pl.pb.tas.teaching_allocation_system.models.enums.UnitType;
import pl.pb.tas.teaching_allocation_system.repositories.CourseProgramRepository;
import pl.pb.tas.teaching_allocation_system.repositories.CourseRepository;
import pl.pb.tas.teaching_allocation_system.repositories.OrganizationalUnitRepository;
import pl.pb.tas.teaching_allocation_system.repositories.StudyProgramRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StudyProgramServiceTest {

	private final StudyProgramRepository programRepository = mock(StudyProgramRepository.class);
	private final CourseProgramRepository courseProgramRepository = mock(CourseProgramRepository.class);
	private final CourseRepository courseRepository = mock(CourseRepository.class);
	private final OrganizationalUnitRepository unitRepository = mock(OrganizationalUnitRepository.class);

	private final StudyProgramService service = new StudyProgramService(
			programRepository, courseProgramRepository, courseRepository, unitRepository);

	private static OrganizationalUnit unit(long id, String name) {
		OrganizationalUnit unit = new OrganizationalUnit(UnitType.FACULTY, name, null);
		ReflectionTestUtils.setField(unit, "id", id);
		return unit;
	}

	private static StudyProgram program(long id, long version, OrganizationalUnit unit) {
		StudyProgram program = new StudyProgram(unit, "INF-B", "Informatyka", StudyLevel.BACHELOR);
		program.setUsosId("DEV-SP1");
		ReflectionTestUtils.setField(program, "id", id);
		ReflectionTestUtils.setField(program, "version", version);
		return program;
	}

	private static Course course(long id, boolean active) {
		Course course = new Course(unit(5L, "Katedra Oprogramowania"), "INF-101",
				"Algorytmy i struktury danych", new BigDecimal("5.0"));
		course.setActive(active);
		ReflectionTestUtils.setField(course, "id", id);
		return course;
	}

	@Test
	void rejectsUnsupportedSortField() {
		assertThatThrownBy(() -> service.getStudyPrograms(null, null, null, 0, 20, new String[]{"secretColumn,asc"}))
				.isInstanceOf(ApplicationException.class)
				.extracting(ex -> ((ApplicationException) ex).getErrorCode())
				.isEqualTo(ErrorCode.VALIDATION_ERROR);
	}

	@Test
	void passesFiltersAndSearchPatternToRepository() {
		when(programRepository.findListItems(any(), any(), any(), any(Pageable.class)))
				.thenReturn(new PageImpl<>(List.of()));

		service.getStudyPrograms(1L, true, "  INFORMATYKA ", 0, 20, new String[]{"name,asc"});

		verify(programRepository).findListItems(eq(1L), eq(true), eq("%informatyka%"), any(Pageable.class));
	}

	@Test
	void missingStudyProgramIsNotFound() {
		when(programRepository.findWithUnitById(42L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.getStudyProgram(42L))
				.isInstanceOf(ApplicationException.class)
				.extracting(ex -> ((ApplicationException) ex).getErrorCode())
				.isEqualTo(ErrorCode.NOT_FOUND);

		assertThatThrownBy(() -> service.updateStudyProgram(42L,
				new UpdateStudyProgramRequest(0L, 1L, "INF-B", "Informatyka", StudyLevel.BACHELOR, null)))
				.isInstanceOf(ApplicationException.class)
				.extracting(ex -> ((ApplicationException) ex).getErrorCode())
				.isEqualTo(ErrorCode.NOT_FOUND);
	}

	@Test
	void createRejectsMissingUnit() {
		when(unitRepository.findById(999L)).thenReturn(Optional.empty());

		CreateStudyProgramRequest request = new CreateStudyProgramRequest(
				999L, "INF-B", "Informatyka", StudyLevel.BACHELOR, null);

		ApplicationException error = catchThrowableOfType(
				() -> service.createStudyProgram(request), ApplicationException.class);
		assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
		assertThat(error.getFieldErrors()).hasSize(1);
		assertThat(error.getFieldErrors().getFirst().field()).isEqualTo("unitId");
		assertThat(error.getFieldErrors().getFirst().code()).isEqualTo("Exists");
	}

	@Test
	void createRejectsInactiveUnit() {
		OrganizationalUnit inactive = unit(1L, "Wydział Zamknięty");
		inactive.setActive(false);
		when(unitRepository.findById(1L)).thenReturn(Optional.of(inactive));

		CreateStudyProgramRequest request = new CreateStudyProgramRequest(
				1L, "INF-B", "Informatyka", StudyLevel.BACHELOR, null);

		ApplicationException error = catchThrowableOfType(
				() -> service.createStudyProgram(request), ApplicationException.class);
		assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
		assertThat(error.getFieldErrors().getFirst().field()).isEqualTo("unitId");
		assertThat(error.getFieldErrors().getFirst().code()).isEqualTo("ActiveUnit");
	}

	@Test
	void createRejectsDuplicateCode() {
		when(unitRepository.findById(1L)).thenReturn(Optional.of(unit(1L, "Wydział Informatyki")));
		when(programRepository.findByCode("INF-B"))
				.thenReturn(Optional.of(program(99L, 0L, unit(2L, "Inny wydział"))));

		CreateStudyProgramRequest request = new CreateStudyProgramRequest(
				1L, "INF-B", "Informatyka", StudyLevel.BACHELOR, null);

		assertThatThrownBy(() -> service.createStudyProgram(request))
				.isInstanceOf(ApplicationException.class)
				.extracting(ex -> ((ApplicationException) ex).getErrorCode())
				.isEqualTo(ErrorCode.CONFLICT);
	}

	@Test
	void createRejectsDuplicateUsosId() {
		when(unitRepository.findById(1L)).thenReturn(Optional.of(unit(1L, "Wydział Informatyki")));
		when(programRepository.findByUsosId("DEV-SP1"))
				.thenReturn(Optional.of(program(99L, 0L, unit(2L, "Inny wydział"))));

		CreateStudyProgramRequest request = new CreateStudyProgramRequest(
				1L, "INF-B", "Informatyka", StudyLevel.BACHELOR, "DEV-SP1");

		assertThatThrownBy(() -> service.createStudyProgram(request))
				.isInstanceOf(ApplicationException.class)
				.extracting(ex -> ((ApplicationException) ex).getErrorCode())
				.isEqualTo(ErrorCode.CONFLICT);
	}

	@Test
	void createStoresActiveProgram() {
		OrganizationalUnit unit = unit(1L, "Wydział Informatyki");
		when(unitRepository.findById(1L)).thenReturn(Optional.of(unit));
		// Hibernate assigns version 0 on insert; the mock must do the same.
		when(programRepository.save(any(StudyProgram.class))).thenAnswer(invocation -> {
			StudyProgram saved = invocation.getArgument(0);
			ReflectionTestUtils.setField(saved, "version", 0L);
			return saved;
		});

		CreateStudyProgramRequest request = new CreateStudyProgramRequest(
				1L, "INF-B", "Informatyka", StudyLevel.BACHELOR, " DEV-SP1 ");

		StudyProgramDetail detail = service.createStudyProgram(request);

		ArgumentCaptor<StudyProgram> savedProgram = ArgumentCaptor.forClass(StudyProgram.class);
		verify(programRepository).save(savedProgram.capture());
		assertThat(savedProgram.getValue().isActive()).isTrue();
		assertThat(savedProgram.getValue().getUsosId()).isEqualTo("DEV-SP1");
		assertThat(detail.active()).isTrue();
		assertThat(detail.code()).isEqualTo("INF-B");
	}

	@Test
	void updateRejectsStaleVersion() {
		when(programRepository.findWithUnitById(7L))
				.thenReturn(Optional.of(program(7L, 5L, unit(1L, "Wydział Informatyki"))));

		UpdateStudyProgramRequest stale = new UpdateStudyProgramRequest(
				4L, 1L, "INF-B", "Informatyka", StudyLevel.BACHELOR, null);

		assertThatThrownBy(() -> service.updateStudyProgram(7L, stale))
				.isInstanceOf(ApplicationException.class)
				.extracting(ex -> ((ApplicationException) ex).getErrorCode())
				.isEqualTo(ErrorCode.CONFLICT);
	}

	@Test
	void updateRejectsCodeOfAnotherProgram() {
		OrganizationalUnit unit = unit(1L, "Wydział Informatyki");
		StudyProgram program = program(7L, 3L, unit);
		when(programRepository.findWithUnitById(7L)).thenReturn(Optional.of(program));
		when(unitRepository.findById(1L)).thenReturn(Optional.of(unit));
		// Another program owns this code.
		when(programRepository.findByCode("INF-B")).thenReturn(Optional.of(program(99L, 0L, unit)));

		UpdateStudyProgramRequest request = new UpdateStudyProgramRequest(
				3L, 1L, "INF-B", "Informatyka", StudyLevel.BACHELOR, null);

		assertThatThrownBy(() -> service.updateStudyProgram(7L, request))
				.isInstanceOf(ApplicationException.class)
				.extracting(ex -> ((ApplicationException) ex).getErrorCode())
				.isEqualTo(ErrorCode.CONFLICT);
	}

	@Test
	void updateReplacesFieldsAndKeepsItsOwnCode() {
		OrganizationalUnit unit = unit(1L, "Wydział Informatyki");
		StudyProgram program = program(7L, 3L, unit);
		when(programRepository.findWithUnitById(7L)).thenReturn(Optional.of(program));
		when(unitRepository.findById(1L)).thenReturn(Optional.of(unit));
		// The program itself has this code: no conflict.
		when(programRepository.findByCode("INF-B")).thenReturn(Optional.of(program));
		when(programRepository.saveAndFlush(any(StudyProgram.class)))
				.thenAnswer(invocation -> invocation.getArgument(0));

		UpdateStudyProgramRequest request = new UpdateStudyProgramRequest(
				3L, 1L, "INF-B", "Informatyka stosowana", StudyLevel.MASTER, null);

		StudyProgramDetail detail = service.updateStudyProgram(7L, request);

		assertThat(program.getName()).isEqualTo("Informatyka stosowana");
		assertThat(program.getLevel()).isEqualTo(StudyLevel.MASTER);
		assertThat(detail.code()).isEqualTo("INF-B");
	}

	@Test
	void setActiveRejectsNoChange() {
		when(programRepository.findWithUnitById(7L))
				.thenReturn(Optional.of(program(7L, 2L, unit(1L, "Wydział"))));

		assertThatThrownBy(() -> service.setActive(7L, true))
				.isInstanceOf(ApplicationException.class)
				.hasMessageContaining("already active")
				.extracting(ex -> ((ApplicationException) ex).getErrorCode())
				.isEqualTo(ErrorCode.CONFLICT);
	}

	@Test
	void getProgramCoursesReturnsVersionAndItems() {
		when(programRepository.findWithUnitById(7L))
				.thenReturn(Optional.of(program(7L, 3L, unit(1L, "Wydział Informatyki"))));
		when(courseProgramRepository.findCourseItemsByStudyProgramId(7L)).thenReturn(List.of(
				new StudyProgramCourseItem(7L, "INF-101", "Algorytmy i struktury danych",
						new BigDecimal("5.0"), (short) 1, true)));

		StudyProgramCoursesResponse response = service.getProgramCourses(7L);

		assertThat(response.version()).isEqualTo(3L);
		assertThat(response.courses()).hasSize(1);
		assertThat(response.courses().getFirst().courseId()).isEqualTo(7L);
		assertThat(response.courses().getFirst().semesterNo()).isEqualTo((short) 1);
	}

	@Test
	void replaceProgramCoursesRejectsStaleVersion() {
		when(programRepository.findWithUnitById(7L))
				.thenReturn(Optional.of(program(7L, 5L, unit(1L, "Wydział Informatyki"))));

		UpdateStudyProgramCoursesRequest stale = new UpdateStudyProgramCoursesRequest(
				4L, List.of(new ProgramCourseRequest(7L, (short) 1, true)));

		assertThatThrownBy(() -> service.replaceProgramCourses(7L, stale))
				.isInstanceOf(ApplicationException.class)
				.hasMessageContaining("changed by someone else")
				.extracting(ex -> ((ApplicationException) ex).getErrorCode())
				.isEqualTo(ErrorCode.CONFLICT);
		verify(courseProgramRepository, never()).deleteByStudyProgramId(any());
	}

	@Test
	void replaceProgramCoursesRejectsDuplicateCourseIds() {
		// Runs before any repository access, so no course mocks are needed.
		UpdateStudyProgramCoursesRequest request = new UpdateStudyProgramCoursesRequest(3L, List.of(
				new ProgramCourseRequest(7L, (short) 1, true),
				new ProgramCourseRequest(7L, (short) 2, false)));

		ApplicationException error = catchThrowableOfType(
				() -> service.replaceProgramCourses(7L, request), ApplicationException.class);
		assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
		assertThat(error.getFieldErrors().getFirst().field()).isEqualTo("courses");
		assertThat(error.getFieldErrors().getFirst().code()).isEqualTo("UniqueCourse");
	}

	@Test
	void replaceProgramCoursesRejectsMissingAndInactiveCourses() {
		when(programRepository.findWithUnitById(7L))
				.thenReturn(Optional.of(program(7L, 3L, unit(1L, "Wydział Informatyki"))));
		when(courseRepository.findById(7L)).thenReturn(Optional.of(course(7L, false)));
		when(courseRepository.findById(12L)).thenReturn(Optional.empty());

		UpdateStudyProgramCoursesRequest request = new UpdateStudyProgramCoursesRequest(3L, List.of(
				new ProgramCourseRequest(7L, (short) 1, true),
				new ProgramCourseRequest(12L, (short) 4, false)));

		ApplicationException error = catchThrowableOfType(
				() -> service.replaceProgramCourses(7L, request), ApplicationException.class);
		assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
		assertThat(error.getFieldErrors()).hasSize(2);
		assertThat(error.getFieldErrors())
				.extracting(pl.pb.tas.teaching_allocation_system.exceptions.ApiFieldError::code)
				.containsExactlyInAnyOrder("ActiveCourse", "Exists");
		assertThat(error.getFieldErrors())
				.extracting(pl.pb.tas.teaching_allocation_system.exceptions.ApiFieldError::field)
				.containsExactly("courses[0].courseId", "courses[1].courseId");
		verify(courseProgramRepository, never()).deleteByStudyProgramId(any());
	}

	@Test
	void replaceProgramCoursesMapsLostVersionRaceToConflict() {
		when(programRepository.findWithUnitById(7L))
				.thenReturn(Optional.of(program(7L, 3L, unit(1L, "Wydział Informatyki"))));
		when(courseRepository.findById(7L)).thenReturn(Optional.of(course(7L, true)));
		// Another change bumped the version after the friendly check.
		when(programRepository.incrementVersion(7L, 3L)).thenReturn(0);

		UpdateStudyProgramCoursesRequest request = new UpdateStudyProgramCoursesRequest(
				3L, List.of(new ProgramCourseRequest(7L, (short) 1, true)));

		assertThatThrownBy(() -> service.replaceProgramCourses(7L, request))
				.isInstanceOf(ApplicationException.class)
				.hasMessageContaining("changed by someone else")
				.extracting(ex -> ((ApplicationException) ex).getErrorCode())
				.isEqualTo(ErrorCode.CONFLICT);
		verify(courseProgramRepository, never()).deleteByStudyProgramId(any());
	}

	@Test
	void replaceProgramCoursesReplacesPlanAndBumpsProgramVersion() {
		OrganizationalUnit unit = unit(1L, "Wydział Informatyki");
		StudyProgram program = program(7L, 3L, unit);
		when(programRepository.findWithUnitById(7L)).thenReturn(Optional.of(program));
		when(courseRepository.findById(7L)).thenReturn(Optional.of(course(7L, true)));
		when(courseRepository.findById(12L)).thenReturn(Optional.of(course(12L, true)));
		when(programRepository.incrementVersion(7L, 3L)).thenReturn(1);
		when(courseProgramRepository.findCourseItemsByStudyProgramId(7L)).thenReturn(List.of(
				new StudyProgramCourseItem(7L, "INF-101", "Algorytmy i struktury danych",
						new BigDecimal("5.0"), (short) 1, true),
				new StudyProgramCourseItem(12L, "INF-102", "Bazy danych",
						new BigDecimal("6.0"), (short) 4, false)));

		UpdateStudyProgramCoursesRequest request = new UpdateStudyProgramCoursesRequest(3L, List.of(
				new ProgramCourseRequest(7L, (short) 1, true),
				new ProgramCourseRequest(12L, (short) 4, false)));

		StudyProgramCoursesResponse response = service.replaceProgramCourses(7L, request);

		// The plan is fully replaced: old rows removed, one row per request item.
		verify(courseProgramRepository).deleteByStudyProgramId(7L);
		ArgumentCaptor<CourseProgram> savedRow = ArgumentCaptor.forClass(CourseProgram.class);
		verify(courseProgramRepository, times(2)).save(savedRow.capture());
		assertThat(savedRow.getAllValues())
				.extracting(row -> row.getId().getCourseId())
				.containsExactlyInAnyOrder(7L, 12L);
		assertThat(savedRow.getAllValues().get(1).getSemesterNo()).isEqualTo((short) 4);
		assertThat(savedRow.getAllValues().get(1).isMandatory()).isFalse();
		// The version bump is compare-and-set on the client's version.
		verify(programRepository).incrementVersion(7L, 3L);
		assertThat(response.version()).isEqualTo(4L);
		assertThat(response.courses()).hasSize(2);
	}
}
