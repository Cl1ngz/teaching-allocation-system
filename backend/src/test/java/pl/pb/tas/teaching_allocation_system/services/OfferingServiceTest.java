package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.CreateOfferingRequest;
import pl.pb.tas.teaching_allocation_system.models.OfferingListItem;
import pl.pb.tas.teaching_allocation_system.models.UpdateOfferingStatusRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.Course;
import pl.pb.tas.teaching_allocation_system.models.entities.CourseOffering;
import pl.pb.tas.teaching_allocation_system.models.entities.OrganizationalUnit;
import pl.pb.tas.teaching_allocation_system.models.entities.Semester;
import pl.pb.tas.teaching_allocation_system.models.enums.AssignmentStatus;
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
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OfferingServiceTest {

	private final CourseOfferingRepository offeringRepository = mock(CourseOfferingRepository.class);
	private final SemesterRepository semesterRepository = mock(SemesterRepository.class);
	private final CourseRepository courseRepository = mock(CourseRepository.class);
	private final ClassGroupRepository classGroupRepository = mock(ClassGroupRepository.class);
	private final TeachingAssignmentRepository assignmentRepository = mock(TeachingAssignmentRepository.class);

	private final OfferingService service = new OfferingService(offeringRepository, semesterRepository,
			courseRepository, classGroupRepository, assignmentRepository);

	private static final BigDecimal HOURS_30 = new BigDecimal("30.00");
	private static final BigDecimal HOURS_15 = new BigDecimal("15.00");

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
			ReflectionTestUtils.setField(offering, "id", 3L);
			ReflectionTestUtils.setField(offering, "version", 0L);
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
	@DisplayName("The same course twice in one semester is CONFLICT")
	void createRejectsCourseAlreadyOffered() {
		when(semesterRepository.findById(1L)).thenReturn(Optional.of(semester(1L)));
		when(courseRepository.findById(7L)).thenReturn(Optional.of(course(7L, 5L, "INF-101", true)));
		when(offeringRepository.findByCourseIdAndSemesterId(7L, 1L))
				.thenReturn(Optional.of(offering(3L, 7L, 5L, OfferingStatus.PLANNED)));

		assertThatThrownBy(() -> service.createOffering(1L, new CreateOfferingRequest(7L)))
				.isInstanceOfSatisfying(ApplicationException.class,
						exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
		verify(offeringRepository, never()).save(any());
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
	@DisplayName("The list carries the assignment cover and passes the unit and status filters to the query")
	void listShowsAssignmentCoverAndFilters() {
		when(semesterRepository.findById(1L)).thenReturn(Optional.of(semester(1L)));
		CourseOffering planned = offering(3L, 7L, 5L, OfferingStatus.PLANNED);
		CourseOffering open = offering(8L, 9L, 9L, OfferingStatus.OPEN);
		// The unit and status filters run in the database query (SF-62); the stubs stand for its results.
		when(offeringRepository.findWithCourseBySemesterId(1L, null, null)).thenReturn(List.of(planned, open));
		when(offeringRepository.findWithCourseBySemesterId(1L, 5L, null)).thenReturn(List.of(planned));
		when(offeringRepository.findWithCourseBySemesterId(1L, null, OfferingStatus.OPEN)).thenReturn(List.of(open));
		when(offeringRepository.findWithCourseBySemesterId(1L, 9L, OfferingStatus.PLANNED)).thenReturn(List.of());
		when(classGroupRepository.findGroupRowsByOfferingIds(anyCollection())).thenReturn(List.of(
				new TestGroupRow(11L, 3L, HOURS_30), new TestGroupRow(12L, 3L, HOURS_15)));
		when(assignmentRepository.sumSharesByOfferingIds(anyCollection(), eq(AssignmentStatus.CANCELLED)))
				.thenReturn(List.of(new TestGroupShare(11L, new BigDecimal("100.00")),
						new TestGroupShare(12L, new BigDecimal("40.00"))));

		List<OfferingListItem> all = service.getOfferings(1L, null, null);

		assertThat(all).hasSize(2);
		OfferingListItem covered = all.get(0);
		assertThat(covered.id()).isEqualTo(3L);
		assertThat(covered.groupCount()).isEqualTo(2);
		assertThat(covered.fullyAssignedGroupCount()).isEqualTo(1);
		assertThat(covered.assignedHours()).isEqualByComparingTo("36.00"); // 30 + 15 x 40%
		assertThat(covered.totalHours()).isEqualByComparingTo("45.00");
		OfferingListItem empty = all.get(1);
		assertThat(empty.groupCount()).isZero();
		assertThat(empty.assignedHours()).isEqualByComparingTo("0.00");
		assertThat(empty.totalHours()).isEqualByComparingTo("0.00");

		assertThat(service.getOfferings(1L, 5L, null)).extracting(OfferingListItem::id).containsExactly(3L);
		assertThat(service.getOfferings(1L, null, OfferingStatus.OPEN)).extracting(OfferingListItem::id)
				.containsExactly(8L);
		assertThat(service.getOfferings(1L, 9L, OfferingStatus.PLANNED)).isEmpty();

		// CANCELLED is the one status that never counts towards the cover; the
		// last call filters everything out and needs no coverage at all.
		verify(assignmentRepository, Mockito.times(3)).sumSharesByOfferingIds(anyCollection(),
				eq(AssignmentStatus.CANCELLED));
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
			"PLANNED, CLOSED",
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
	@DisplayName("Patching to the current status is CONFLICT, a missing offering NOT_FOUND")
	void statusRejectsSameStatusOrMissingOffering() {
		when(offeringRepository.findWithCourseById(3L))
				.thenReturn(Optional.of(offering(3L, 7L, 5L, OfferingStatus.PLANNED)));
		when(offeringRepository.findWithCourseById(4L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.updateStatus(3L, new UpdateOfferingStatusRequest(OfferingStatus.PLANNED)))
				.isInstanceOfSatisfying(ApplicationException.class,
						exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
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
		ReflectionTestUtils.setField(semester, "id", id);
		return semester;
	}

	private static Course course(long id, long unitId, String code, boolean active) {
		OrganizationalUnit unit = new OrganizationalUnit(UnitType.DEPARTMENT, "Katedra Oprogramowania", null);
		ReflectionTestUtils.setField(unit, "id", unitId);
		Course course = new Course(unit, code, "Algorytmy i struktury danych", new BigDecimal("5.0"));
		course.setActive(active);
		ReflectionTestUtils.setField(course, "id", id);
		return course;
	}

	private static CourseOffering offering(long id, long courseId, long unitId, OfferingStatus status) {
		CourseOffering offering = new CourseOffering(course(courseId, unitId, "INF-101", true), semester(1L));
		offering.setStatus(status);
		ReflectionTestUtils.setField(offering, "id", id);
		ReflectionTestUtils.setField(offering, "version", 0L);
		return offering;
	}

	private record TestGroupRow(Long groupId, Long offeringId, BigDecimal hours)
			implements ClassGroupRepository.GroupRow {

		@Override
		public Long getGroupId() {
			return groupId;
		}

		@Override
		public Long getOfferingId() {
			return offeringId;
		}

		@Override
		public BigDecimal getHours() {
			return hours;
		}
	}

	private record TestGroupShare(Long groupId, BigDecimal shareSum)
			implements TeachingAssignmentRepository.GroupShareRow {

		@Override
		public Long getGroupId() {
			return groupId;
		}

		@Override
		public BigDecimal getShareSum() {
			return shareSum;
		}
	}
}
