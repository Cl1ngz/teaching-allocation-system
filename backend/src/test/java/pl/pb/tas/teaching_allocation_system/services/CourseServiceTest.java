package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.CourseClassHoursRequest;
import pl.pb.tas.teaching_allocation_system.models.CreateCourseRequest;
import pl.pb.tas.teaching_allocation_system.models.CourseDetail;
import pl.pb.tas.teaching_allocation_system.models.UpdateCourseRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicDegree;
import pl.pb.tas.teaching_allocation_system.models.entities.ClassType;
import pl.pb.tas.teaching_allocation_system.models.entities.Course;
import pl.pb.tas.teaching_allocation_system.models.entities.CourseClassHours;
import pl.pb.tas.teaching_allocation_system.models.entities.OrganizationalUnit;
import pl.pb.tas.teaching_allocation_system.models.enums.UnitType;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicDegreeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.ClassGroupRepository;
import pl.pb.tas.teaching_allocation_system.repositories.ClassTypeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.CourseClassHoursRepository;
import pl.pb.tas.teaching_allocation_system.repositories.CourseRepository;
import pl.pb.tas.teaching_allocation_system.repositories.OrganizationalUnitRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CourseServiceTest {

	private final CourseRepository courseRepository = mock(CourseRepository.class);
	private final CourseClassHoursRepository classHoursRepository = mock(CourseClassHoursRepository.class);
	private final OrganizationalUnitRepository unitRepository = mock(OrganizationalUnitRepository.class);
	private final AcademicDegreeRepository degreeRepository = mock(AcademicDegreeRepository.class);
	private final ClassTypeRepository classTypeRepository = mock(ClassTypeRepository.class);
	private final ClassGroupRepository classGroupRepository = mock(ClassGroupRepository.class);

	private final CourseService service = new CourseService(courseRepository, classHoursRepository,
			unitRepository, degreeRepository, classTypeRepository, classGroupRepository);

	private static OrganizationalUnit unit(long id, String name) {
		OrganizationalUnit unit = new OrganizationalUnit(UnitType.DEPARTMENT, name, null);
		ReflectionTestUtils.setField(unit, "id", id);
		return unit;
	}

	private static Course course(long id, long version, OrganizationalUnit unit, boolean active) {
		Course course = new Course(unit, "INF-101", "Algorytmy i struktury danych", new BigDecimal("5.0"));
		course.setActive(active);
		ReflectionTestUtils.setField(course, "id", id);
		ReflectionTestUtils.setField(course, "version", version);
		return course;
	}

	private static ClassType classType(long id, String code) {
		ClassType classType = new ClassType(code, code.toLowerCase(), BigDecimal.ONE);
		ReflectionTestUtils.setField(classType, "id", id);
		return classType;
	}

	@Test
	void rejectsUnsupportedSortField() {
		assertThatThrownBy(() -> service.getCourses(null, null, null, null, 0, 20, new String[]{"secretColumn:asc"}))
				.isInstanceOf(ApplicationException.class)
				.extracting(ex -> ((ApplicationException) ex).getErrorCode())
				.isEqualTo(ErrorCode.VALIDATION_ERROR);
	}

	@Test
	void passesFiltersAndSearchPatternToRepository() {
		when(courseRepository.findListItems(any(), any(), any(), any(), any(Pageable.class)))
				.thenReturn(new PageImpl<>(List.of()));

		service.getCourses(5L, null, true, "  ALGORYTMY ", 0, 20, new String[]{"name:asc"});

		verify(courseRepository).findListItems(eq(5L), isNull(), eq(true), eq("%algorytmy%"), any(Pageable.class));
	}

	@Test
	void passesStudyProgramFilterToRepository() {
		when(courseRepository.findListItems(any(), any(), any(), any(), any(Pageable.class)))
				.thenReturn(new PageImpl<>(List.of()));

		service.getCourses(null, 9L, null, null, 0, 20, null);

		verify(courseRepository).findListItems(isNull(), eq(9L), isNull(), isNull(), any(Pageable.class));
	}

	@Test
	void acceptsSortValuesAsSpringMvcDeliversThem() {
		when(courseRepository.findListItems(any(), any(), any(), any(), any(Pageable.class)))
				.thenReturn(new PageImpl<>(List.of()));

		// "?sort=name:asc&sort=ects:desc" and "?sort=name:asc,ects:desc" both arrive as two elements.
		service.getCourses(null, null, null, null, 0, 20, new String[]{"name:asc", "ects:desc"});
		service.getCourses(null, null, null, null, 0, 20, new String[]{"name:asc"});
		// "?sort=name&sort=ects": two fields, default direction.
		service.getCourses(null, null, null, null, 0, 20, new String[]{"name", "ects"});
	}

	@Test
	void rejectsUnknownSortDirection() {
		assertThatThrownBy(() -> service.getCourses(null, null, null, null, 0, 20, new String[]{"name:sideways"}))
				.isInstanceOf(ApplicationException.class)
				.extracting(ex -> ((ApplicationException) ex).getErrorCode())
				.isEqualTo(ErrorCode.VALIDATION_ERROR);
	}

	@Test
	void mapsDetailWithClassHoursAndDegree() {
		OrganizationalUnit unit = unit(5L, "Katedra Oprogramowania");
		Course course = course(7L, 3L, unit, true);
		course.setNameEn("Algorithms and Data Structures");
		course.setUsosId("DEV-C1");
		AcademicDegree degree = new AcademicDegree("DR", "doktor", 2);
		ReflectionTestUtils.setField(degree, "id", 2L);
		course.setMinDegree(degree);
		when(courseRepository.findWithUnitAndMinDegreeById(7L)).thenReturn(Optional.of(course));
		when(classHoursRepository.findWithClassTypeByCourseId(7L))
				.thenReturn(List.of(new CourseClassHours(course, classType(1L, "LECTURE"), new BigDecimal("30.00"))));

		CourseDetail detail = service.getCourse(7L);

		assertThat(detail.id()).isEqualTo(7L);
		assertThat(detail.code()).isEqualTo("INF-101");
		assertThat(detail.unitName()).isEqualTo("Katedra Oprogramowania");
		assertThat(detail.minDegreeCode()).isEqualTo("DR");
		assertThat(detail.version()).isEqualTo(3L);
		assertThat(detail.classHours()).hasSize(1);
		assertThat(detail.classHours().getFirst().classTypeCode()).isEqualTo("LECTURE");
		assertThat(detail.classHours().getFirst().hours()).isEqualByComparingTo("30.00");
	}

	@Test
	void updateRejectsStaleVersion() {
		when(courseRepository.findWithUnitAndMinDegreeById(7L))
				.thenReturn(Optional.of(course(7L, 5L, unit(5L, "Katedra"), true)));

		UpdateCourseRequest stale = new UpdateCourseRequest(
				4L, 5L, "INF-101", "Algorytmy", null, new BigDecimal("5.0"), null, null, List.of());

		assertThatThrownBy(() -> service.updateCourse(7L, stale))
				.isInstanceOf(ApplicationException.class)
				.extracting(ex -> ((ApplicationException) ex).getErrorCode())
				.isEqualTo(ErrorCode.CONFLICT);
	}

	@Test
	void missingCourseIsNotFoundAndMissingReferencesAreValidationErrors() {
		when(courseRepository.findWithUnitAndMinDegreeById(42L)).thenReturn(Optional.empty());
		assertThatThrownBy(() -> service.getCourse(42L))
				.isInstanceOf(ApplicationException.class)
				.extracting(ex -> ((ApplicationException) ex).getErrorCode())
				.isEqualTo(ErrorCode.NOT_FOUND);

		when(unitRepository.findById(999L)).thenReturn(Optional.empty());
		CreateCourseRequest missingUnit = new CreateCourseRequest(
				999L, "INF-101", "Algorytmy", null, new BigDecimal("5.0"), null, null, List.of());
		ApplicationException unitError = catchThrowableOfType(
				() -> service.createCourse(missingUnit), ApplicationException.class);
		assertThat(unitError.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
		assertThat(unitError.getFieldErrors()).hasSize(1);
		assertThat(unitError.getFieldErrors().getFirst().field()).isEqualTo("unitId");
		assertThat(unitError.getFieldErrors().getFirst().code()).isEqualTo("Exists");

		when(unitRepository.findById(5L)).thenReturn(Optional.of(unit(5L, "Katedra Oprogramowania")));
		when(degreeRepository.findById(77L)).thenReturn(Optional.empty());
		CreateCourseRequest missingDegree = new CreateCourseRequest(
				5L, "INF-101", "Algorytmy", null, new BigDecimal("5.0"), null, 77L, List.of());
		assertThat(catchThrowableOfType(() -> service.createCourse(missingDegree), ApplicationException.class)
				.getFieldErrors().getFirst().field()).isEqualTo("minDegreeId");

		when(classTypeRepository.findById(9L)).thenReturn(Optional.empty());
		CreateCourseRequest missingClassType = new CreateCourseRequest(
				5L, "INF-101", "Algorytmy", null, new BigDecimal("5.0"), null, null,
				List.of(new CourseClassHoursRequest(9L, new BigDecimal("15.00"))));
		assertThat(catchThrowableOfType(() -> service.createCourse(missingClassType), ApplicationException.class)
				.getFieldErrors().getFirst().field()).isEqualTo("classTypeId");
	}

	@Test
	void createRejectsInactiveUnit() {
		OrganizationalUnit inactive = unit(5L, "Katedra Zamknieta");
		inactive.setActive(false);
		when(unitRepository.findById(5L)).thenReturn(Optional.of(inactive));

		CreateCourseRequest request = new CreateCourseRequest(
				5L, "INF-103", "Sieci", null, new BigDecimal("4.0"), null, null, List.of());

		ApplicationException error = catchThrowableOfType(
				() -> service.createCourse(request), ApplicationException.class);
		assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
		assertThat(error.getFieldErrors().getFirst().field()).isEqualTo("unitId");
		assertThat(error.getFieldErrors().getFirst().code()).isEqualTo("ActiveUnit");
	}

	@Test
	void rejectsDuplicateClassTypesInClassHours() {
		// Runs before any repository access, so no mocks are needed.
		List<CourseClassHoursRequest> hours = List.of(
				new CourseClassHoursRequest(1L, new BigDecimal("30.00")),
				new CourseClassHoursRequest(2L, new BigDecimal("15.00")),
				new CourseClassHoursRequest(1L, new BigDecimal("45.00")));
		CreateCourseRequest request = new CreateCourseRequest(
				5L, "INF-104", "Sieci II", null, new BigDecimal("4.0"), null, null, hours);

		ApplicationException error = catchThrowableOfType(
				() -> service.createCourse(request), ApplicationException.class);
		assertThat(error.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
		assertThat(error.getFieldErrors().getFirst().field()).isEqualTo("classHours");
		assertThat(error.getFieldErrors().getFirst().code()).isEqualTo("UniqueClassType");
	}

	@Test
	void createRejectsDuplicateCode() {
		when(unitRepository.findById(5L)).thenReturn(Optional.of(unit(5L, "Katedra Oprogramowania")));
		when(courseRepository.findByCode("INF-101"))
				.thenReturn(Optional.of(course(99L, 0L, unit(1L, "Inna katedra"), true)));

		CreateCourseRequest request = new CreateCourseRequest(
				5L, "INF-101", "Algorytmy", null, new BigDecimal("5.0"), null, null, List.of());

		assertThatThrownBy(() -> service.createCourse(request))
				.isInstanceOf(ApplicationException.class)
				.extracting(ex -> ((ApplicationException) ex).getErrorCode())
				.isEqualTo(ErrorCode.CONFLICT);
	}

	@Test
	void createStoresActiveCourseAndSavesClassHours() {
		when(unitRepository.findById(5L)).thenReturn(Optional.of(unit(5L, "Katedra Oprogramowania")));
		// Hibernate assigns version 0 on insert; the mock must do the same.
		when(courseRepository.save(any(Course.class))).thenAnswer(invocation -> {
			Course saved = invocation.getArgument(0);
			ReflectionTestUtils.setField(saved, "version", 0L);
			return saved;
		});
		when(classTypeRepository.findById(1L)).thenReturn(Optional.of(classType(1L, "LECTURE")));

		CreateCourseRequest request = new CreateCourseRequest(5L, "INF-102", "Bazy danych", "Databases",
				new BigDecimal("6.0"), "DEV-C2", null, List.of(new CourseClassHoursRequest(1L, new BigDecimal("15.00"))));

		CourseDetail detail = service.createCourse(request);

		ArgumentCaptor<Course> savedCourse = ArgumentCaptor.forClass(Course.class);
		verify(courseRepository).save(savedCourse.capture());
		assertThat(savedCourse.getValue().isActive()).isTrue();
		verify(classHoursRepository).save(any(CourseClassHours.class));
		assertThat(detail.active()).isTrue();
		assertThat(detail.code()).isEqualTo("INF-102");
	}

	@Test
	void updateReplacesClassHoursAndKeepsItsOwnCode() {
		OrganizationalUnit unit = unit(5L, "Katedra Oprogramowania");
		Course course = course(7L, 3L, unit, true);
		course.setUsosId("DEV-C1");
		when(courseRepository.findWithUnitAndMinDegreeById(7L)).thenReturn(Optional.of(course));
		when(unitRepository.findById(5L)).thenReturn(Optional.of(unit));
		// The course itself has this code: no conflict.
		when(courseRepository.findByCode("INF-101")).thenReturn(Optional.of(course));
		when(courseRepository.saveAndFlush(any(Course.class)))
				.thenAnswer(invocation -> invocation.getArgument(0));
		when(classTypeRepository.findById(1L)).thenReturn(Optional.of(classType(1L, "LECTURE")));

		UpdateCourseRequest request = new UpdateCourseRequest(3L, 5L, "INF-101", "Algorytmy i struktury danych",
				"Algorithms", new BigDecimal("5.0"), "DEV-C1", null,
				List.of(new CourseClassHoursRequest(1L, new BigDecimal("30.00"))));

		CourseDetail detail = service.updateCourse(7L, request);

		verify(classHoursRepository).deleteByCourseId(7L);
		verify(classHoursRepository).save(any(CourseClassHours.class));
		assertThat(detail.code()).isEqualTo("INF-101");
	}

	@Test
	void setActiveRejectsNoChange() {
		when(courseRepository.findWithUnitAndMinDegreeById(7L))
				.thenReturn(Optional.of(course(7L, 2L, unit(5L, "Katedra"), false)));

		assertThatThrownBy(() -> service.setActive(7L, false))
				.isInstanceOf(ApplicationException.class)
				.hasMessageContaining("already inactive")
				.extracting(ex -> ((ApplicationException) ex).getErrorCode())
				.isEqualTo(ErrorCode.CONFLICT);
	}

	@Test
	void updateRejectsRemovalOfClassTypeUsedByGroups() {
		OrganizationalUnit unit = unit(5L, "Katedra Oprogramowania");
		Course course = course(7L, 3L, unit, true);
		when(courseRepository.findWithUnitAndMinDegreeById(7L)).thenReturn(Optional.of(course));
		when(unitRepository.findById(5L)).thenReturn(Optional.of(unit));
		when(courseRepository.findByCode("INF-101")).thenReturn(Optional.of(course));
		when(classHoursRepository.findWithClassTypeByCourseId(7L)).thenReturn(List.of(
				new CourseClassHours(course, classType(1L, "LECTURE"), new BigDecimal("30.00")),
				new CourseClassHours(course, classType(3L, "LAB"), new BigDecimal("15.00"))));
		when(classGroupRepository.findUsedClassTypeIds(eq(7L), any())).thenReturn(Set.of(3L));

		// The new list drops LAB.
		UpdateCourseRequest request = new UpdateCourseRequest(3L, 5L, "INF-101", "Algorytmy", null,
				new BigDecimal("5.0"), null, null, List.of(new CourseClassHoursRequest(1L, new BigDecimal("30.00"))));

		ApplicationException error = catchThrowableOfType(
                () -> service.updateCourse(7L, request), ApplicationException.class);
		assertThat(error.getErrorCode()).isEqualTo(ErrorCode.CONFLICT);
		assertThat(error.getMessage()).contains("LAB");
		verify(classHoursRepository, never()).deleteByCourseId(any());
	}

	@Test
	void updateAllowsRemovalOfClassTypeWithoutGroups() {
		OrganizationalUnit unit = unit(5L, "Katedra Oprogramowania");
		Course course = course(7L, 3L, unit, true);
		when(courseRepository.findWithUnitAndMinDegreeById(7L)).thenReturn(Optional.of(course));
		when(unitRepository.findById(5L)).thenReturn(Optional.of(unit));
		when(courseRepository.findByCode("INF-101")).thenReturn(Optional.of(course));
		when(courseRepository.saveAndFlush(any(Course.class)))
				.thenAnswer(invocation -> invocation.getArgument(0));
		when(classHoursRepository.findWithClassTypeByCourseId(7L)).thenReturn(List.of(
				new CourseClassHours(course, classType(1L, "LECTURE"), new BigDecimal("30.00")),
				new CourseClassHours(course, classType(3L, "LAB"), new BigDecimal("15.00"))));
		when(classGroupRepository.findUsedClassTypeIds(eq(7L), any())).thenReturn(Set.of());
		when(classTypeRepository.findById(1L)).thenReturn(Optional.of(classType(1L, "LECTURE")));

		UpdateCourseRequest request = new UpdateCourseRequest(3L, 5L, "INF-101", "Algorytmy", null,
				new BigDecimal("5.0"), null, null, List.of(new CourseClassHoursRequest(1L, new BigDecimal("30.00"))));

		CourseDetail detail = service.updateCourse(7L, request);

		verify(classHoursRepository).deleteByCourseId(7L);
		verify(classHoursRepository).save(any(CourseClassHours.class));
		assertThat(detail.code()).isEqualTo("INF-101");
	}
}
