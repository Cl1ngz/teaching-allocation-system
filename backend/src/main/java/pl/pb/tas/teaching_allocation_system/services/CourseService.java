package pl.pb.tas.teaching_allocation_system.services;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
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

@Service
public class CourseService {

	private static final int DEFAULT_SIZE = 20;
	private static final int MAX_SIZE = 100;
	private static final Set<String> SORT_FIELDS = Set.of(
			"id", "code", "name", "nameEn", "ects", "active", "unitName");
	private static final Map<String, String> SORT_PROPERTIES = Map.of(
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
		int resolvedSize = size == null ? DEFAULT_SIZE : size;

		Page<CourseListItem> items = courseRepository.findListItems(unitId, studyProgramId, active,
				searchPattern(q), PageRequest.of(page, resolvedSize, resolveSort(sort)));
		return new PageResponse<>(items.getContent(), items.getNumber(), items.getSize(),
				items.getTotalElements(), items.getTotalPages());
	}

	@Transactional(readOnly = true)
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
			throw new ApplicationException(ErrorCode.CONFLICT,
					"The course was changed by someone else. Reload it and try again.");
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
			throw new ApplicationException(ErrorCode.CONFLICT,
					"Course " + id + " is already " + (active ? "active" : "inactive") + ".");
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
				.orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND,
						"Course " + id + " does not exist."));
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
					throw new ApplicationException(ErrorCode.CONFLICT,
							"Course with code " + code + " already exists.");
				});
		String normalizedUsosId = blankToNull(usosId);
		if (normalizedUsosId != null) {
			courseRepository.findByUsosId(normalizedUsosId)
					.filter(other -> !other.getId().equals(currentId))
					.ifPresent(other -> {
						throw new ApplicationException(ErrorCode.CONFLICT,
								"Course with USOS id " + normalizedUsosId + " already exists.");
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
			throw new ApplicationException(ErrorCode.CONFLICT,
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

	/**
	 * Spring MVC splits comma-separated parameter values into separate array
	 * elements, so "sort=name,asc" arrives as ["name", "asc"] (encoding the
	 * comma does not help: it is decoded before splitting). All elements are
	 * flattened into one token list; a token is a direction when it is
	 * literally "asc"/"desc", otherwise the next sort field.
	 */
	private Sort resolveSort(String[] sort) {
		if (sort == null || sort.length == 0) {
			return Sort.by(Sort.Order.asc("c.id"));
		}

		String[] tokens = String.join(",", sort).split(",");
		Sort sortResult = Sort.unsorted();
		for (int i = 0; i < tokens.length;) {
			String field = tokens[i].trim();
			if (!SORT_FIELDS.contains(field)) {
				throw ApplicationException.invalidField("sort",  "SortValidColumn", "unsupported sort field");
			}

			Sort.Direction direction = Sort.Direction.ASC;
			if (i + 1 < tokens.length) {
				String next = tokens[i + 1].trim();
				if (next.equalsIgnoreCase("asc") || next.equalsIgnoreCase("desc")) {
					direction = Sort.Direction.fromString(next.toUpperCase(Locale.ROOT));
					i++;
				}
			}
			sortResult = sortResult.and(Sort.by(direction, SORT_PROPERTIES.get(field)));
			i++;
		}
		return sortResult;
	}

	private static String searchPattern(String q) {
		if (q == null || q.isBlank()) {
			return null;
		}
		return "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
	}

	private static String blankToNull(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.trim();
	}
}
