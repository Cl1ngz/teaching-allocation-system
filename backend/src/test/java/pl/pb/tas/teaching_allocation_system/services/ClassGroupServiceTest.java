package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.ClassGroupListItem;
import pl.pb.tas.teaching_allocation_system.models.CreateClassGroupRequest;
import pl.pb.tas.teaching_allocation_system.models.GenerateClassGroupsRequest;
import pl.pb.tas.teaching_allocation_system.models.UpdateClassGroupRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.ClassGroup;
import pl.pb.tas.teaching_allocation_system.models.entities.ClassType;
import pl.pb.tas.teaching_allocation_system.models.entities.Course;
import pl.pb.tas.teaching_allocation_system.models.entities.CourseClassHours;
import pl.pb.tas.teaching_allocation_system.models.entities.CourseOffering;
import pl.pb.tas.teaching_allocation_system.models.enums.OfferingStatus;
import pl.pb.tas.teaching_allocation_system.repositories.ClassGroupRepository;
import pl.pb.tas.teaching_allocation_system.repositories.ClassTypeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.CourseClassHoursRepository;
import pl.pb.tas.teaching_allocation_system.repositories.CourseOfferingRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeachingAssignmentRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ClassGroupServiceTest {

	private final ClassGroupRepository classGroupRepository = mock(ClassGroupRepository.class);
	private final CourseOfferingRepository offeringRepository = mock(CourseOfferingRepository.class);
	private final ClassTypeRepository classTypeRepository = mock(ClassTypeRepository.class);
	private final CourseClassHoursRepository classHoursRepository = mock(CourseClassHoursRepository.class);
	private final TeachingAssignmentRepository assignmentRepository = mock(TeachingAssignmentRepository.class);
	private final AtomicInteger savedGroups = new AtomicInteger();

	private final ClassGroupService service = new ClassGroupService(classGroupRepository, offeringRepository,
			classTypeRepository, classHoursRepository, assignmentRepository);

	private static final BigDecimal HOURS_30 = new BigDecimal("30.00");
	private static final BigDecimal HOURS_15 = new BigDecimal("15.00");

	@Test
	@DisplayName("Hours default to the course's planned hours for the class type")
	void createDefaultsHoursFromCourseClassHours() {
		givenOpenOffering(3L, 7L);
		ClassType lab = classType(3L, "LAB");
		when(classTypeRepository.findById(3L)).thenReturn(Optional.of(lab));
		when(classHoursRepository.findByCourseIdAndClassTypeId(7L, 3L))
				.thenReturn(Optional.of(new CourseClassHours(course(7L), lab, HOURS_30)));
		when(classGroupRepository.findExistingGroupCodes(eq(3L), eq(3L), anyList())).thenReturn(List.of());
		when(classGroupRepository.save(any())).thenAnswer(invocation -> {
			ClassGroup group = invocation.getArgument(0);
			ReflectionTestUtils.setField(group, "id", 11L);
			ReflectionTestUtils.setField(group, "version", 0L);
			return group;
		});

		ClassGroupListItem created = service.createGroup(3L,
				new CreateClassGroupRequest(3L, "L1", null, 24));

		assertThat(created.id()).isEqualTo(11L);
		assertThat(created.groupCode()).isEqualTo("L1");
		assertThat(created.hours()).isEqualByComparingTo("30.00");
		assertThat(created.studentCount()).isEqualTo(24);
		assertThat(created.allocationPercent()).isEqualByComparingTo("0.00");
		assertThat(created.unallocatedHours()).isEqualByComparingTo("30.00");
	}

	@Test
	@DisplayName("Explicit hours override the course's planned hours")
	void createUsesExplicitHours() {
		givenOpenOffering(3L, 7L);
		ClassType lab = classType(3L, "LAB");
		when(classTypeRepository.findById(3L)).thenReturn(Optional.of(lab));
		when(classHoursRepository.findByCourseIdAndClassTypeId(7L, 3L))
				.thenReturn(Optional.of(new CourseClassHours(course(7L), lab, HOURS_30)));
		when(classGroupRepository.findExistingGroupCodes(eq(3L), eq(3L), anyList())).thenReturn(List.of());
		when(classGroupRepository.save(any())).thenAnswer(invocation -> {
			ClassGroup group = invocation.getArgument(0);
			ReflectionTestUtils.setField(group, "id", 11L);
			ReflectionTestUtils.setField(group, "version", 0L);
			return group;
		});

		ClassGroupListItem created = service.createGroup(3L,
				new CreateClassGroupRequest(3L, "L1", HOURS_15, null));

		assertThat(created.hours()).isEqualByComparingTo("15.00");
		assertThat(created.studentCount()).isNull();
	}

	@Test
	@DisplayName("The offering must exist and must not be CLOSED")
	void createRejectsMissingOrClosedOffering() {
		when(offeringRepository.findById(3L)).thenReturn(Optional.empty());
		when(offeringRepository.findById(4L))
				.thenReturn(Optional.of(offering(4L, 7L, OfferingStatus.CLOSED)));

		assertThatThrownBy(() -> service.createGroup(3L, new CreateClassGroupRequest(3L, "L1", null, null)))
				.isInstanceOfSatisfying(ApplicationException.class,
						exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
		assertThatThrownBy(() -> service.createGroup(4L, new CreateClassGroupRequest(3L, "L1", null, null)))
				.isInstanceOfSatisfying(ApplicationException.class,
						exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
	}

	@Test
	@DisplayName("The class type must exist and be one of the course's, else VALIDATION_ERROR")
	void createRejectsUnknownOrMissingClassType() {
		givenOpenOffering(3L, 7L);
		when(classTypeRepository.findById(3L)).thenReturn(Optional.empty());
		when(classTypeRepository.findById(4L)).thenReturn(Optional.of(classType(4L, "TUTORIAL")));
		when(classHoursRepository.findByCourseIdAndClassTypeId(7L, 4L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.createGroup(3L, new CreateClassGroupRequest(3L, "L1", null, null)))
				.isInstanceOfSatisfying(ApplicationException.class, exception -> {
					assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
					assertThat(exception.getFieldErrors().get(0).field()).isEqualTo("classTypeId");
					assertThat(exception.getFieldErrors().get(0).code()).isEqualTo("Exists");
				});
		assertThatThrownBy(() -> service.createGroup(3L, new CreateClassGroupRequest(4L, "L1", null, null)))
				.isInstanceOfSatisfying(ApplicationException.class, exception -> {
					assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
					assertThat(exception.getFieldErrors().get(0).code()).isEqualTo("CourseClassType");
				});
		verify(classGroupRepository, never()).save(any());
	}

	@Test
	@DisplayName("A group code taken for the class type in the offering is CONFLICT")
	void createRejectsDuplicateGroupCode() {
		givenOpenOffering(3L, 7L);
		ClassType lab = classType(3L, "LAB");
		when(classTypeRepository.findById(3L)).thenReturn(Optional.of(lab));
		when(classHoursRepository.findByCourseIdAndClassTypeId(7L, 3L))
				.thenReturn(Optional.of(new CourseClassHours(course(7L), lab, HOURS_30)));
		when(classGroupRepository.findExistingGroupCodes(3L, 3L, List.of("L1"))).thenReturn(List.of("L1"));

		assertThatThrownBy(() -> service.createGroup(3L, new CreateClassGroupRequest(3L, "L1", null, null)))
				.isInstanceOfSatisfying(ApplicationException.class,
						exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
		verify(classGroupRepository, never()).save(any());
	}

	@Test
	@DisplayName("Generate creates codePrefix + 1..count with the default hours")
	void generateCreatesNumberedGroups() {
		givenOpenOffering(3L, 7L);
		ClassType lab = classType(3L, "LAB");
		when(classTypeRepository.findById(3L)).thenReturn(Optional.of(lab));
		when(classHoursRepository.findByCourseIdAndClassTypeId(7L, 3L))
				.thenReturn(Optional.of(new CourseClassHours(course(7L), lab, HOURS_30)));
		when(classGroupRepository.findExistingGroupCodes(eq(3L), eq(3L), anyList())).thenReturn(List.of());
		when(classGroupRepository.save(any())).thenAnswer(invocation -> {
			ClassGroup group = invocation.getArgument(0);
			ReflectionTestUtils.setField(group, "id", 11L + savedGroups.incrementAndGet());
			ReflectionTestUtils.setField(group, "version", 0L);
			return group;
		});

		List<ClassGroupListItem> created = service.generateGroups(3L,
				new GenerateClassGroupsRequest(3L, 4, "L", null, 20));

		assertThat(created).extracting(ClassGroupListItem::groupCode).containsExactly("L1", "L2", "L3", "L4");
		assertThat(created).extracting(ClassGroupListItem::hours)
				.allSatisfy(hours -> assertThat((BigDecimal) hours).isEqualByComparingTo("30.00"));
		assertThat(created).extracting(ClassGroupListItem::studentCount).containsOnly(20);
	}

	@Test
	@DisplayName("Generate is all-or-nothing: one code collision means nothing is created")
	void generateIsAllOrNothing() {
		givenOpenOffering(3L, 7L);
		ClassType lab = classType(3L, "LAB");
		when(classTypeRepository.findById(3L)).thenReturn(Optional.of(lab));
		when(classHoursRepository.findByCourseIdAndClassTypeId(7L, 3L))
				.thenReturn(Optional.of(new CourseClassHours(course(7L), lab, HOURS_30)));
		when(classGroupRepository.findExistingGroupCodes(eq(3L), eq(3L), anyList()))
				.thenReturn(List.of("L3"));

		assertThatThrownBy(() -> service.generateGroups(3L,
				new GenerateClassGroupsRequest(3L, 4, "L", null, null)))
				.isInstanceOfSatisfying(ApplicationException.class,
						exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
		verify(classGroupRepository, never()).save(any());
	}

	@Test
	@DisplayName("Generate rejects a prefix whose longest code exceeds the column size")
	void generateRejectsPrefixTooLong() {
		givenOpenOffering(3L, 7L);
		ClassType lab = classType(3L, "LAB");
		when(classTypeRepository.findById(3L)).thenReturn(Optional.of(lab));
		when(classHoursRepository.findByCourseIdAndClassTypeId(7L, 3L))
				.thenReturn(Optional.of(new CourseClassHours(course(7L), lab, HOURS_30)));

		assertThatThrownBy(() -> service.generateGroups(3L,
				new GenerateClassGroupsRequest(3L, 100, "L".repeat(28), null, null)))
				.isInstanceOfSatisfying(ApplicationException.class, exception -> {
					assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_ERROR);
					assertThat(exception.getFieldErrors().get(0).field()).isEqualTo("codePrefix");
				});
		verify(classGroupRepository, never()).save(any());
	}

	@Test
	@DisplayName("The group list shows allocation and unallocated hours per group")
	void listShowsAllocation() {
		when(offeringRepository.findById(3L)).thenReturn(Optional.of(offering(3L, 7L, OfferingStatus.OPEN)));
		ClassGroup l1 = group(11L, 3L, classType(3L, "LAB"), "L1", HOURS_30);
		ClassGroup tutorial = group(12L, 3L, classType(2L, "TUTORIAL"), "T1", HOURS_15);
		when(classGroupRepository.findWithClassTypeByOfferingId(3L)).thenReturn(List.of(l1, tutorial));
		when(assignmentRepository.sumSharesByOfferingIds(anyCollection(), any()))
				.thenReturn(List.of(new TestGroupShare(11L, new BigDecimal("60.00"))));

		List<ClassGroupListItem> groups = service.getGroups(3L);

		assertThat(groups).hasSize(2);
		assertThat(groups.get(0).groupCode()).isEqualTo("L1");
		assertThat(groups.get(0).allocationPercent()).isEqualByComparingTo("60.00");
		assertThat(groups.get(0).unallocatedHours()).isEqualByComparingTo("12.00"); // 30 - 30 x 60%
		assertThat(groups.get(1).allocationPercent()).isEqualByComparingTo("0.00");
		assertThat(groups.get(1).unallocatedHours()).isEqualByComparingTo("15.00");
	}

	@Test
	@DisplayName("Listing the groups of a missing offering is NOT_FOUND")
	void listRejectsMissingOffering() {
		when(offeringRepository.findById(3L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.getGroups(3L))
				.isInstanceOfSatisfying(ApplicationException.class,
						exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
	}

	@Test
	@DisplayName("Updating requires the current version; a stale one is CONFLICT")
	void updateRejectsStaleVersion() {
		ClassGroup group = group(11L, 3L, classType(3L, "LAB"), "L1", HOURS_30);
		ReflectionTestUtils.setField(group, "version", 2L);
		when(classGroupRepository.findWithClassTypeById(11L)).thenReturn(Optional.of(group));

		assertThatThrownBy(() -> service.updateGroup(11L, new UpdateClassGroupRequest(1L, HOURS_15, null)))
				.isInstanceOfSatisfying(ApplicationException.class,
						exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
		verify(classGroupRepository, never()).saveAndFlush(any());
	}

	@Test
	@DisplayName("Updating changes the hours and the student count")
	void updateChangesHoursAndStudentCount() {
		ClassGroup group = group(11L, 3L, classType(3L, "LAB"), "L1", HOURS_30);
		ReflectionTestUtils.setField(group, "version", 2L);
		when(classGroupRepository.findWithClassTypeById(11L)).thenReturn(Optional.of(group));
		when(classGroupRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
		when(assignmentRepository.sumSharesByOfferingIds(anyCollection(), any())).thenReturn(List.of());

		ClassGroupListItem updated = service.updateGroup(11L, new UpdateClassGroupRequest(2L, HOURS_15, 30));

		assertThat(updated.hours()).isEqualByComparingTo("15.00");
		assertThat(updated.studentCount()).isEqualTo(30);
		assertThat(updated.unallocatedHours()).isEqualByComparingTo("15.00");
	}

	@Test
	@DisplayName("Updating a missing group is NOT_FOUND")
	void updateRejectsMissingGroup() {
		when(classGroupRepository.findWithClassTypeById(11L)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.updateGroup(11L, new UpdateClassGroupRequest(2L, HOURS_15, null)))
				.isInstanceOfSatisfying(ApplicationException.class,
						exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
	}

	@Test
	@DisplayName("One group is returned with its allocation; a missing one is NOT_FOUND")
	void getGroupReturnsItOrNotFound() {
		ClassGroup group = group(11L, 3L, classType(3L, "LAB"), "L1", HOURS_30);
		when(classGroupRepository.findWithClassTypeById(11L)).thenReturn(Optional.of(group));
		when(classGroupRepository.findWithClassTypeById(12L)).thenReturn(Optional.empty());
		when(assignmentRepository.sumSharesByOfferingIds(anyCollection(), any()))
				.thenReturn(List.of(new TestGroupShare(11L, new BigDecimal("50.00"))));

		ClassGroupListItem found = service.getGroup(11L);

		assertThat(found.groupCode()).isEqualTo("L1");
		assertThat(found.unallocatedHours()).isEqualByComparingTo("15.00");
		assertThatThrownBy(() -> service.getGroup(12L))
				.isInstanceOfSatisfying(ApplicationException.class,
						exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
	}

	private void givenOpenOffering(long offeringId, long courseId) {
		when(offeringRepository.findById(offeringId))
				.thenReturn(Optional.of(offering(offeringId, courseId, OfferingStatus.OPEN)));
	}

	private static Course course(long id) {
		Course course = new Course(null, "INF-101", "Algorytmy i struktury danych", new BigDecimal("5.0"));
		ReflectionTestUtils.setField(course, "id", id);
		return course;
	}

	private static ClassType classType(long id, String code) {
		ClassType classType = new ClassType(code, code.toLowerCase(), BigDecimal.ONE);
		ReflectionTestUtils.setField(classType, "id", id);
		return classType;
	}

	private static CourseOffering offering(long id, long courseId, OfferingStatus status) {
		CourseOffering offering = new CourseOffering(course(courseId), null);
		offering.setStatus(status);
		ReflectionTestUtils.setField(offering, "id", id);
		return offering;
	}

	private static ClassGroup group(long id, long offeringId, ClassType classType, String groupCode,
			BigDecimal hours) {
		ClassGroup group = new ClassGroup(offering(offeringId, 7L, OfferingStatus.OPEN), classType, groupCode, hours);
		ReflectionTestUtils.setField(group, "id", id);
		ReflectionTestUtils.setField(group, "version", 0L);
		return group;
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
