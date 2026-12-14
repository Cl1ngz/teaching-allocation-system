package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.CreateOfferingRequest;
import pl.pb.tas.teaching_allocation_system.models.OfferingListItem;
import pl.pb.tas.teaching_allocation_system.models.UpdateOfferingStatusRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.Course;
import pl.pb.tas.teaching_allocation_system.models.entities.CourseOffering;
import pl.pb.tas.teaching_allocation_system.models.entities.OrganizationalUnit;
import pl.pb.tas.teaching_allocation_system.models.entities.Semester;
import pl.pb.tas.teaching_allocation_system.models.enums.OfferingStatus;
import pl.pb.tas.teaching_allocation_system.models.enums.Term;
import pl.pb.tas.teaching_allocation_system.models.enums.UnitType;
import pl.pb.tas.teaching_allocation_system.repositories.ClassGroupRepository;
import pl.pb.tas.teaching_allocation_system.repositories.CourseOfferingRepository;
import pl.pb.tas.teaching_allocation_system.repositories.CourseRepository;
import pl.pb.tas.teaching_allocation_system.repositories.SemesterRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeachingAssignmentRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static pl.pb.tas.teaching_allocation_system.TestHelper.setId;
import static pl.pb.tas.teaching_allocation_system.TestHelper.setVersion;

class OfferingServiceTest {

	private final CourseOfferingRepository offeringRepository = mock(CourseOfferingRepository.class);
	private final SemesterRepository semesterRepository = mock(SemesterRepository.class);
	private final CourseRepository courseRepository = mock(CourseRepository.class);
	private final ClassGroupRepository classGroupRepository = mock(ClassGroupRepository.class);
	private final TeachingAssignmentRepository assignmentRepository = mock(TeachingAssignmentRepository.class);

	private final OfferingService service = new OfferingService(offeringRepository, semesterRepository,
			courseRepository, classGroupRepository, assignmentRepository);

	@Test
	@DisplayName("A new offering starts PLANNED with an empty assignment cover")
	void createOffersCourseAsPlanned() {
		Semester semester = semester(1L);
		Course course = course(7L, 5L, "INF-101", true);
		when(semesterRepository.findById(1L)).thenReturn(Optional.of(semester));
		when(courseRepository.findById(7L)).thenReturn(Optional.of(course));
		when(offeringRepository.findByCourseIdAndSemesterId(7L, 1L)).thenReturn(Optional.empty());
		when(offeringRepository.save(any())).thenAnswer(invocation -> {
			CourseOffering offering = invocation.getArgument(0);
			setId(offering, 3L);
			setVersion(offering, 0L);
			return offering;
		});

		OfferingListItem created = service.createOffering(1L, new CreateOfferingRequest(7L));

		assertThat(created.id()).isEqualTo(3L);
		assertThat(created.semesterId()).isEqualTo(1L);
		assertThat(created.courseCode()).isEqualTo("INF-101");
		assertThat(created.status()).isEqualTo(OfferingStatus.PLANNED);
		assertThat(created.groupCount()).isZero();
		assertThat(created.fullyAssignedGroupCount()).isZero();
		assertThat(created.assignedHours()).isEqualByComparingTo("0.00");
		assertThat(created.totalHours()).isEqualByComparingTo("0.00");
	}

	@Test
	@DisplayName("A course referenced from the body must exist and be active, else VALIDATION_ERROR")
	void createRejectsMissingOrInactiveCourse() {
		when(semesterRepository.findById(1L)).thenReturn(Optional.of(semester(1L)));
		when(courseRepository.findById(7L)).thenReturn(Optional.empty());
		when(courseRepository.findById(8L)).thenReturn(Optional.of(course(8L, 5L, "INF-102", false)));

		assertThatThrownBy(() -> service.createOffering(1L, new CreateOfferingRequest(7L)))
				.isInstanceOfSatisfying(ApplicationException.class, exception -> {
					assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
					assertThat(exception.getFieldErrors()).hasSize(1);
					assertThat(exception.getFieldErrors().get(0).field()).isEqualTo("courseId");
				});

		assertThatThrownBy(() -> service.createOffering(1L, new CreateOfferingRequest(8L)))
				.isInstanceOfSatisfying(ApplicationException.class, exception -> {
					assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
					assertThat(exception.getFieldErrors().get(0).field()).isEqualTo("courseId");
				});
	}

	@Test
	@DisplayName("The semester in the path must exist, else NOT_FOUND")
	void createRejectsMissingSemester() {
		when(semesterRepository.findById(1L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.createOffering(1L, new CreateOfferingRequest(7L)))
				.isInstanceOfSatisfying(ApplicationException.class,
						exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
	}

	@Test
	@DisplayName("Listing the offerings of a missing semester is NOT_FOUND")
	void listRejectsMissingSemester() {
		when(semesterRepository.findById(1L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.getOfferings(1L, null, null))
				.isInstanceOfSatisfying(ApplicationException.class,
						exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
	}

	@ParameterizedTest
	@CsvSource({
			"PLANNED, OPEN",
			"OPEN, PLANNED",
			"OPEN, CLOSED",
			"CLOSED, OPEN"
	})
	@DisplayName("One-step status transitions are allowed")
	void statusMovesOneStep(OfferingStatus from, OfferingStatus to) {
		CourseOffering offering = offering(3L, 7L, 5L, from);
		when(offeringRepository.findWithCourseById(3L)).thenReturn(Optional.of(offering));
		when(offeringRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

		OfferingListItem updated = service.updateStatus(3L, new UpdateOfferingStatusRequest(to));

		assertThat(updated.status()).isEqualTo(to);
	}

	@ParameterizedTest
	@CsvSource({
			"CLOSED, PLANNED"
	})
	@DisplayName("Jumping over a step is CONFLICT")
	void statusRejectsJumps(OfferingStatus from, OfferingStatus to) {
		when(offeringRepository.findWithCourseById(3L))
				.thenReturn(Optional.of(offering(3L, 7L, 5L, from)));

		assertThatThrownBy(() -> service.updateStatus(3L, new UpdateOfferingStatusRequest(to)))
				.isInstanceOfSatisfying(ApplicationException.class,
						exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
		verify(offeringRepository, never()).saveAndFlush(any());
	}

	@Test
	@DisplayName("Patching the status of a missing offering is NOT_FOUND")
	void statusOfMissingOfferingIsNotFound() {
		when(offeringRepository.findWithCourseById(4L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.updateStatus(4L, new UpdateOfferingStatusRequest(OfferingStatus.OPEN)))
				.isInstanceOfSatisfying(ApplicationException.class,
						exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
	}

	@Test
	@DisplayName("One offering is returned with its cover; a missing one is NOT_FOUND")
	void getOfferingReturnsItOrNotFound() {
		when(offeringRepository.findWithCourseById(3L))
				.thenReturn(Optional.of(offering(3L, 7L, 5L, OfferingStatus.OPEN)));
		when(offeringRepository.findWithCourseById(4L)).thenReturn(Optional.empty());

		OfferingListItem offering = service.getOffering(3L);

		assertThat(offering.id()).isEqualTo(3L);
		assertThat(offering.status()).isEqualTo(OfferingStatus.OPEN);
		assertThat(offering.groupCount()).isZero();
		assertThatThrownBy(() -> service.getOffering(4L))
				.isInstanceOfSatisfying(ApplicationException.class,
						exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
	}

	private static Semester semester(long id) {
		Semester semester = new Semester(null, Term.WINTER, LocalDate.of(2026, 10, 1), LocalDate.of(2027, 2, 14));
		setId(semester, id);
		return semester;
	}

	private static Course course(long id, long unitId, String code, boolean active) {
		OrganizationalUnit unit = new OrganizationalUnit(UnitType.DEPARTMENT, "Katedra Oprogramowania", null);
		setId(unit, unitId);
		Course course = new Course(unit, code, "Algorytmy i struktury danych", new BigDecimal("5.0"));
		course.setActive(active);
		setId(course, id);
		return course;
	}

	private static CourseOffering offering(long id, long courseId, long unitId, OfferingStatus status) {
		CourseOffering offering = new CourseOffering(course(courseId, unitId, "INF-101", true), semester(1L));
		offering.setStatus(status);
		setId(offering, id);
		setVersion(offering, 0L);
		return offering;
	}
}
