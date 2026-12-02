package pl.pb.tas.teaching_allocation_system.services;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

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

	public CourseService(CourseRepository courseRepository, CourseClassHoursRepository classHoursRepository,
			OrganizationalUnitRepository unitRepository, AcademicDegreeRepository degreeRepository,
			ClassTypeRepository classTypeRepository) {
		this.courseRepository = courseRepository;
		this.classHoursRepository = classHoursRepository;
		this.unitRepository = unitRepository;
		this.degreeRepository = degreeRepository;
		this.classTypeRepository = classTypeRepository;
	}

	public PageResponse<CourseListItem> getCourses(
			Long unitId, Boolean active, String q, int page, Integer size, String[] sort) {
		if (page < 0) {
			throw invalidParameter("Parameter 'page' must be greater than or equal to 0.");
		}
		int resolvedSize = size == null ? DEFAULT_SIZE : size;
		if (resolvedSize < 1 || resolvedSize > MAX_SIZE) {
			throw invalidParameter("Parameter 'size' must be between 1 and 100.");
		}

		Page<CourseListItem> items = courseRepository.findListItems(unitId, active, searchPattern(q),
				PageRequest.of(page, resolvedSize, resolveSort(sort)));
		return new PageResponse<>(items.getContent(), items.getNumber(), items.getSize(),
				items.getTotalElements(), items.getTotalPages());
	}

	@Transactional(readOnly = true)
	public CourseDetail getCourse(long id) {
		return toDetail(requireCourse(id));
	}

	@Transactional
	public CourseDetail createCourse(CreateCourseRequest request) {
		OrganizationalUnit unit = requireUnit(request.unitId());
		AcademicDegree degree = request.minDegreeId() == null ? null : requireDegree(request.minDegreeId());
		assertUnique(null, request.code(), request.usosId());

		Course course = new Course(unit, request.code(), request.name(), request.ects());
		course.setNameEn(blankToNull(request.nameEn()));
		course.setUsosId(blankToNull(request.usosId()));
		course.setMinDegree(degree);
		course.setActive(false);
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
		OrganizationalUnit unit = requireUnit(request.unitId());
		AcademicDegree degree = request.minDegreeId() == null ? null : requireDegree(request.minDegreeId());
		assertUnique(id, request.code(), request.usosId());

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

	private OrganizationalUnit requireUnit(Long id) {
		return unitRepository.findById(id)
				.orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND,
						"Organizational unit " + id + " does not exist."));
	}

	private AcademicDegree requireDegree(Long id) {
		return degreeRepository.findById(id)
				.orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND,
						"Academic degree " + id + " does not exist."));
	}

	private ClassType requireClassType(Long id) {
		return classTypeRepository.findById(id)
				.orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND,
						"Class type " + id + " does not exist."));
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

	private Sort resolveSort(String[] sort) {
		if (sort == null || sort.length == 0) {
			return Sort.by(Sort.Order.asc("c.id"));
		}

		Sort sortResult = Sort.unsorted();
		for (String value : sort) {
			if (value == null || value.isBlank()) {
				throw invalidParameter("Parameter 'sort' contains an invalid value.");
			}
			String[] parts = value.split(",", -1);
			String field = parts[0].trim();
			if (!SORT_FIELDS.contains(field)) {
				throw invalidParameter("Unsupported sort field: " + field + ".");
			}

			Sort.Direction direction = Sort.Direction.ASC;
			if (parts.length == 2) {
				try {
					direction = Sort.Direction.fromString(parts[1].trim().toUpperCase(Locale.ROOT));
				} catch (IllegalArgumentException exception) {
					throw invalidParameter("Parameter 'sort' has an invalid direction. Use asc or desc.");
				}
			} else if (parts.length != 1) {
				throw invalidParameter("Parameter 'sort' must use the format field or field,direction.");
			}
			sortResult = sortResult.and(Sort.by(direction, SORT_PROPERTIES.get(field)));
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

	private static ApplicationException invalidParameter(String message) {
		return new ApplicationException(ErrorCode.VALIDATION_ERROR, message);
	}
}
