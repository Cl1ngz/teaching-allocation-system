package pl.pb.tas.teaching_allocation_system.services;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.models.CourseClassHoursItem;
import pl.pb.tas.teaching_allocation_system.models.CourseClassHoursRequest;
import pl.pb.tas.teaching_allocation_system.models.CourseDetail;
import pl.pb.tas.teaching_allocation_system.models.CourseListItem;
import pl.pb.tas.teaching_allocation_system.models.CreateCourseRequest;
import pl.pb.tas.teaching_allocation_system.models.PageResponse;
import pl.pb.tas.teaching_allocation_system.models.UpdateCourseRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicDegree;
import pl.pb.tas.teaching_allocation_system.models.entities.ClassType;
import pl.pb.tas.teaching_allocation_system.models.entities.Course;
import pl.pb.tas.teaching_allocation_system.models.entities.CourseClassHours;
import pl.pb.tas.teaching_allocation_system.models.entities.OrganizationalUnit;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicDegreeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.ClassGroupRepository;
import pl.pb.tas.teaching_allocation_system.repositories.ClassTypeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.CourseClassHoursRepository;
import pl.pb.tas.teaching_allocation_system.repositories.CourseRepository;
import pl.pb.tas.teaching_allocation_system.repositories.OrganizationalUnitRepository;
import pl.pb.tas.teaching_allocation_system.services.helpers.Paging;
import pl.pb.tas.teaching_allocation_system.services.helpers.SortParser;

import static pl.pb.tas.teaching_allocation_system.services.helpers.QueryValues.blankToNull;
import static pl.pb.tas.teaching_allocation_system.services.helpers.QueryValues.searchPattern;

@Service
@Transactional(readOnly = true)
public class CourseService {

	private static final Sort DEFAULT_SORT = Sort.by(Sort.Order.asc("c.id"));
	/** Sort fields of the API mapped to the query properties. */
	private static final Map<String, String> SORT_COLUMNS = Map.of(
			"id", "c.id",
			"code", "c.code",
			"name", "c.name",
			"nameEn", "c.nameEn",
			"ects", "c.ects",
			"active", "c.active",
			"unitName", "u.name");

	private final CourseRepository courseRepository;
	private final CourseClassHoursRepository classHoursRepository;
	private final OrganizationalUnitRepository unitRepository;
	private final AcademicDegreeRepository degreeRepository;
	private final ClassTypeRepository classTypeRepository;
	private final ClassGroupRepository classGroupRepository;

	public CourseService(CourseRepository courseRepository, CourseClassHoursRepository classHoursRepository,
			OrganizationalUnitRepository unitRepository, AcademicDegreeRepository degreeRepository,
			ClassTypeRepository classTypeRepository, ClassGroupRepository classGroupRepository) {
		this.courseRepository = courseRepository;
		this.classHoursRepository = classHoursRepository;
		this.unitRepository = unitRepository;
		this.degreeRepository = degreeRepository;
		this.classTypeRepository = classTypeRepository;
		this.classGroupRepository = classGroupRepository;
	}

	public PageResponse<CourseListItem> getCourses(
			Long unitId, Long studyProgramId, Boolean active, String q, int page, Integer size, String[] sort) {
		Page<CourseListItem> items = courseRepository.findListItems(unitId, studyProgramId, active,
				searchPattern(q), Paging.pageRequest(page, size, SortParser.parse(sort, SORT_COLUMNS, DEFAULT_SORT)));
		return Paging.response(items);
	}

	public CourseDetail getCourse(long id) {
		return toDetail(requireCourse(id));
	}

	@Transactional
	public CourseDetail createCourse(CreateCourseRequest request) {
		assertNoDuplicateClassTypes(request.classHours());
		OrganizationalUnit unit = requireActiveUnit(request.unitId());
		AcademicDegree degree = request.minDegreeId() == null ? null : requireDegree(request.minDegreeId());
		assertUnique(null, request.code(), request.usosId());

		Course course = new Course(unit, request.code(), request.name(), request.ects());
		course.setNameEn(blankToNull(request.nameEn()));
		course.setUsosId(blankToNull(request.usosId()));
		course.setMinDegree(degree);
		course.setActive(true);

		course = courseRepository.save(course);
		saveClassHours(course, request.classHours());
		return toDetail(course);
	}

	@Transactional
	public CourseDetail updateCourse(long id, UpdateCourseRequest request) {
		Course course = requireCourse(id);
		if (!course.getVersion().equals(request.version())) {
			throw ApplicationException.staleVersion("course");
		}
		assertNoDuplicateClassTypes(request.classHours());
		OrganizationalUnit unit = requireActiveUnit(request.unitId());
		AcademicDegree degree = request.minDegreeId() == null ? null : requireDegree(request.minDegreeId());
		assertUnique(id, request.code(), request.usosId());
		assertClassTypesNotUsedByGroups(course, request.classHours());
		course.setUnit(unit);
		course.setMinDegree(degree);
		course.setCode(request.code());
		course.setName(request.name());
		course.setNameEn(blankToNull(request.nameEn()));
		course.setUsosId(blankToNull(request.usosId()));
		course.setEcts(request.ects());
		courseRepository.saveAndFlush(course);
		replaceClassHours(course, request.classHours());
		return toDetail(course);
	}

	@Transactional
	public CourseDetail setActive(long id, boolean active) {
		Course course = requireCourse(id);
		if (course.isActive() == active) {
			throw ApplicationException.alreadyInState("course", active ? "active" : "inactive");
		}
		course.setActive(active);
		courseRepository.saveAndFlush(course);
		return toDetail(course);
	}

	private CourseDetail toDetail(Course course) {
		List<CourseClassHoursItem> classHours = classHoursRepository
				.findWithClassTypeByCourseId(course.getId()).stream()
				.map(row -> new CourseClassHoursItem(row.getClassType().getId(),
						row.getClassType().getCode(), row.getClassType().getName(), row.getHours()))
				.toList();
		AcademicDegree degree = course.getMinDegree();
		return new CourseDetail(course.getId(), course.getCode(), course.getName(), course.getNameEn(),
				course.getEcts(), course.getUsosId(), course.isActive(), course.getVersion(),
				course.getUnit().getId(), course.getUnit().getName(),
				degree == null ? null : degree.getId(),
				degree == null ? null : degree.getCode(),
				degree == null ? null : degree.getName(),
				classHours);
	}

	private Course requireCourse(long id) {
		return courseRepository.findWithUnitAndMinDegreeById(id)
				.orElseThrow(() -> ApplicationException.notFound("course"));
	}

	private OrganizationalUnit requireActiveUnit(Long id) {
		OrganizationalUnit unit = unitRepository.findById(id)
				.orElseThrow(() -> ApplicationException.invalidField("unitId", "Exists",
						"unit does not exist"));
		if (!unit.isActive()) {
			throw ApplicationException.invalidField("unitId", "ActiveUnit", "unit must be active");
		}
		return unit;
	}

	private AcademicDegree requireDegree(Long id) {
		return degreeRepository.findById(id)
				.orElseThrow(() -> ApplicationException.invalidField("minDegreeId", "Exists",
						"degree does not exist"));
	}

	private ClassType requireClassType(Long id) {
		return classTypeRepository.findById(id)
				.orElseThrow(() -> ApplicationException.invalidField("classTypeId", "Exists",
						"class type does not exist"));
	}

	private void assertUnique(Long currentId, String code, String usosId) {
		courseRepository.findByCode(code)
				.filter(other -> !other.getId().equals(currentId))
				.ifPresent(other -> {
					throw ApplicationException.alreadyExists("course", "code");
				});
		String normalizedUsosId = blankToNull(usosId);
		if (normalizedUsosId != null) {
			courseRepository.findByUsosId(normalizedUsosId)
					.filter(other -> !other.getId().equals(currentId))
					.ifPresent(other -> {
						throw ApplicationException.alreadyExists("course", "USOS id");
					});
		}
	}

	/** One row per class type; checked before any database access (the unique constraint is the backstop). */
	private static void assertNoDuplicateClassTypes(List<CourseClassHoursRequest> classHours) {
		if (classHours == null) {
			return;
		}
		Set<Long> seen = new HashSet<>();
		for (CourseClassHoursRequest row : classHours) {
			if (!seen.add(row.classTypeId())) {
				throw ApplicationException.invalidField("classHours", "UniqueClassType",
						"each class type may appear at most once");
			}
		}
	}

	/**
	 * Replacing classHours removes types that groups of the course's offerings
	 * may still attend. The schema cannot express this (class_groups references
	 * the course only through the offering), so the check lives here.
	 */
	private void assertClassTypesNotUsedByGroups(Course course, List<CourseClassHoursRequest> classHours) {
		Set<Long> requestedIds = classHours.stream()
				.map(CourseClassHoursRequest::classTypeId)
				.collect(Collectors.toSet());
		Map<Long, String> removed = new HashMap<>();
		for (CourseClassHours row : classHoursRepository.findWithClassTypeByCourseId(course.getId())) {
			ClassType type = row.getClassType();
			if (!requestedIds.contains(type.getId())) {
				removed.put(type.getId(), type.getCode());
			}
		}
		if (removed.isEmpty()) {
			return;
		}
		Set<Long> used = classGroupRepository.findUsedClassTypeIds(course.getId(), removed.keySet());
		if (!used.isEmpty()) {
			String codes = used.stream().map(removed::get).sorted().collect(Collectors.joining(", "));
			throw ApplicationException.conflict(
					"Class type " + codes + " is still used by groups of this course.");
		}
	}

	private void replaceClassHours(Course course, List<CourseClassHoursRequest> classHours) {
		classHoursRepository.deleteByCourseId(course.getId());
		saveClassHours(course, classHours);
	}

	private void saveClassHours(Course course, List<CourseClassHoursRequest> classHours) {
		if (classHours == null) {
			return;
		}
		for (CourseClassHoursRequest row : classHours) {
			classHoursRepository.save(new CourseClassHours(
					course, requireClassType(row.classTypeId()), row.hours()));
		}
	}
}
