package pl.pb.tas.teaching_allocation_system.services;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.CreateTeacherRequest;
import pl.pb.tas.teaching_allocation_system.models.PageResponse;
import pl.pb.tas.teaching_allocation_system.models.TeacherDetail;
import pl.pb.tas.teaching_allocation_system.models.TeacherEmploymentItem;
import pl.pb.tas.teaching_allocation_system.models.TeacherListItem;
import pl.pb.tas.teaching_allocation_system.models.TeacherSpecializationItem;
import pl.pb.tas.teaching_allocation_system.models.TeacherSummary;
import pl.pb.tas.teaching_allocation_system.models.UpdateTeacherRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicDegree;
import pl.pb.tas.teaching_allocation_system.models.entities.Employment;
import pl.pb.tas.teaching_allocation_system.models.entities.Teacher;
import pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicDegreeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.EmploymentRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherSpecializationRepository;

@Service
public class TeacherService {

	private static final int DEFAULT_SIZE = 20;
	private static final int MAX_SIZE = 100;
	private static final Set<String> SORT_FIELDS = Set.of(
			"id", "firstName", "lastName", "email", "active",
			"degreeCode", "unitName", "positionName");
	private static final Map<String, String> SORT_PROPERTIES = Map.of(
			"id", "id",
			"firstName", "firstName",
			"lastName", "lastName",
			"email", "email",
			"active", "active",
			"degreeCode", "d.code",
			"unitName", "u.name",
			"positionName", "p.name");

	private final TeacherRepository teacherRepository;
	private final AcademicDegreeRepository degreeRepository;
	private final EmploymentRepository employmentRepository;
	private final TeacherSpecializationRepository teacherSpecializationRepository;
	private final Clock clock;

	@Autowired
	public TeacherService(TeacherRepository teacherRepository,
			AcademicDegreeRepository degreeRepository,
			EmploymentRepository employmentRepository,
			TeacherSpecializationRepository teacherSpecializationRepository,
			Clock clock) {
		this.teacherRepository = teacherRepository;
		this.degreeRepository = degreeRepository;
		this.employmentRepository = employmentRepository;
		this.teacherSpecializationRepository = teacherSpecializationRepository;
		this.clock = clock;
	}

	public PageResponse<TeacherListItem> getTeachers(int page, Integer size, String[] sort) {
		return getTeachers(null, null, null, page, size, sort);
	}

	public PageResponse<TeacherListItem> getTeachers(
			Boolean active, Long unitId, String q, int page, Integer size, String[] sort) {
		if (page < 0) {
			throw invalidParameter("Parameter 'page' must be greater than or equal to 0.");
		}
		int resolvedSize = size == null ? DEFAULT_SIZE : size;
		if (resolvedSize < 1 || resolvedSize > MAX_SIZE) {
			throw invalidParameter("Parameter 'size' must be between 1 and 100.");
		}

		Sort resolvedSort = resolveSort(sort);
		Page<TeacherSummary> summaries = teacherRepository.findSummaries(
				LocalDate.now(clock), active, unitId, searchPattern(q),
				PageRequest.of(page, resolvedSize, resolvedSort));

		List<TeacherListItem> content = summaries.getContent().stream()
				.map(summary -> new TeacherListItem(
						summary.id(), summary.firstName(), summary.lastName(), summary.email(),
						summary.degreeCode(), summary.degreeName(),
						summary.unitId(), summary.unitName(), summary.positionName(),
						summary.active()))
				.toList();

		return new PageResponse<>(
				content,
				summaries.getNumber(),
				summaries.getSize(),
				summaries.getTotalElements(),
				summaries.getTotalPages());
	}

	@Transactional(readOnly = true)
	public TeacherDetail getTeacher(long id) {
		return toDetail(requireTeacher(id));
	}

	@Transactional
	public TeacherDetail createTeacher(CreateTeacherRequest request) {
		AcademicDegree degree = requireDegree(request.academicDegreeId());
		String normalizedEmail = normalizeEmail(request.email());
		String normalizedUsosId = blankToNull(request.usosId());
		assertUnique(null, normalizedEmail, normalizedUsosId);

		Teacher teacher = new Teacher(
				degree,
				request.firstName().trim(),
				request.lastName().trim(),
				normalizedEmail);
		teacher.setUsosId(normalizedUsosId);
		teacher.setActive(true);

		Teacher saved = teacherRepository.save(teacher);
		return toDetail(saved, List.of(), List.of());
	}

	@Transactional
	public TeacherDetail updateTeacher(long id, UpdateTeacherRequest request) {
		Teacher teacher = requireTeacher(id);
		AcademicDegree degree = requireDegree(request.academicDegreeId());
		String normalizedEmail = normalizeEmail(request.email());
		String normalizedUsosId = blankToNull(request.usosId());
		assertUnique(id, normalizedEmail, normalizedUsosId);

		teacher.setAcademicDegree(degree);
		teacher.setFirstName(request.firstName().trim());
		teacher.setLastName(request.lastName().trim());
		teacher.setEmail(normalizedEmail);
		teacher.setUsosId(normalizedUsosId);

		Teacher saved = teacherRepository.saveAndFlush(teacher);
		return toDetail(saved);
	}

	@Transactional
	public TeacherDetail setActive(long id, boolean active) {
		Teacher teacher = requireTeacher(id);
		if (teacher.isActive() == active) {
			throw new ApplicationException(ErrorCode.CONFLICT,
					"Teacher " + id + " is already " + (active ? "active" : "inactive") + ".");
		}
		teacher.setActive(active);
		Teacher saved = teacherRepository.saveAndFlush(teacher);
		return toDetail(saved);
	}

	private TeacherDetail toDetail(Teacher teacher) {
		List<Employment> employments = employmentRepository.findByTeacherIdOrderByValidFromDesc(teacher.getId());
		List<TeacherSpecializationItem> specializations = teacherSpecializationRepository
				.findWithSpecializationByTeacherIdOrderBySpecializationNameAsc(teacher.getId()).stream()
				.map(SpecializationService::toTeacherItem)
				.toList();
		return toDetail(teacher, employments, specializations);
	}

	private TeacherDetail toDetail(Teacher teacher, List<Employment> employments,
			List<TeacherSpecializationItem> specializations) {
		LocalDate today = LocalDate.now(clock);
		Employment currentPrimary = employments.stream()
				.filter(e -> e.getEmploymentType() == EmploymentType.PRIMARY && e.isActiveOn(today))
				.min(Comparator.comparing(Employment::getId))
				.orElse(null);

		List<TeacherEmploymentItem> employmentItems = employments.stream()
				.map(e -> new TeacherEmploymentItem(
						e.getId(),
						e.getUnit().getId(),
						e.getUnit().getName(),
						e.getPosition().getId(),
						e.getPosition().getCode(),
						e.getPosition().getName(),
						e.getEmployeeGroup(),
						e.getEmploymentType(),
						e.getFte(),
						e.getValidFrom(),
						e.getValidTo(),
						e.isActiveOn(today)))
				.toList();

		AcademicDegree degree = teacher.getAcademicDegree();
		return new TeacherDetail(
				teacher.getId(),
				teacher.getFirstName(),
				teacher.getLastName(),
				teacher.getEmail(),
				teacher.getUsosId(),
				teacher.isActive(),
				degree.getId(),
				degree.getCode(),
				degree.getName(),
				currentPrimary == null ? null : currentPrimary.getUnit().getId(),
				currentPrimary == null ? null : currentPrimary.getUnit().getName(),
				currentPrimary == null ? null : currentPrimary.getPosition().getName(),
				employmentItems,
				specializations);
	}

	private Teacher requireTeacher(long id) {
		return teacherRepository.findWithDegreeById(id)
				.orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND,
						"Teacher " + id + " does not exist."));
	}

	private AcademicDegree requireDegree(Long id) {
		return degreeRepository.findById(id)
				.orElseThrow(() -> ApplicationException.invalidField("academicDegreeId", "Exists",
						"academic degree does not exist"));
	}

	private void assertUnique(Long currentId, String normalizedEmail, String normalizedUsosId) {
		teacherRepository.findByEmailIgnoreCase(normalizedEmail)
				.filter(other -> !other.getId().equals(currentId))
				.ifPresent(other -> {
					throw new ApplicationException(ErrorCode.CONFLICT,
							"Teacher with email " + normalizedEmail + " already exists.");
				});
		if (normalizedUsosId != null) {
			teacherRepository.findByUsosId(normalizedUsosId)
					.filter(other -> !other.getId().equals(currentId))
					.ifPresent(other -> {
						throw new ApplicationException(ErrorCode.CONFLICT,
								"Teacher with USOS id " + normalizedUsosId + " already exists.");
					});
		}
	}

	/**
	 * Spring MVC splits comma-separated parameter values into separate array
	 * elements, so "sort=lastName,desc" arrives as ["lastName", "desc"]. All
	 * elements are flattened into one token list; a token is a direction when it
	 * is literally "asc"/"desc", otherwise the next sort field.
	 */
	private Sort resolveSort(String[] sort) {
		if (sort == null || sort.length == 0) {
			return Sort.by(
					Sort.Order.asc("lastName"),
					Sort.Order.asc("firstName"),
					Sort.Order.asc("id"));
		}

		for (String value : sort) {
			if (value == null || value.isBlank()) {
				throw invalidParameter("Parameter 'sort' contains an invalid value.");
			}
		}

		String[] tokens = String.join(",", sort).split(",", -1);
		Sort sortResult = Sort.unsorted();
		for (int i = 0; i < tokens.length;) {
			String field = tokens[i].trim();
			if (!SORT_FIELDS.contains(field)) {
				throw invalidParameter("Unsupported sort field: " + field + ".");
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

	private static String normalizeEmail(String email) {
		return email.trim().toLowerCase(Locale.ROOT);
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
