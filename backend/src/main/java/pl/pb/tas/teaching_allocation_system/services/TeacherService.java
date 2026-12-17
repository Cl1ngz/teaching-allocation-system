package pl.pb.tas.teaching_allocation_system.services;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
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
import pl.pb.tas.teaching_allocation_system.services.helpers.Paging;
import pl.pb.tas.teaching_allocation_system.services.helpers.SortParser;

import static pl.pb.tas.teaching_allocation_system.services.helpers.QueryValues.blankToNull;
import static pl.pb.tas.teaching_allocation_system.services.helpers.QueryValues.searchPattern;

@Service
@Transactional(readOnly = true)
public class TeacherService {

	private static final Sort DEFAULT_SORT = Sort.by(
			Sort.Order.asc("lastName"),
			Sort.Order.asc("firstName"),
			Sort.Order.asc("id"));
	/** Sort fields of the API mapped to the query properties. */
	private static final Map<String, String> SORT_COLUMNS = Map.of(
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
		Page<TeacherSummary> summaries = teacherRepository.findSummaries(
				LocalDate.now(clock), active, unitId, searchPattern(q),
				Paging.pageRequest(page, size, SortParser.parse(sort, SORT_COLUMNS, DEFAULT_SORT)));

		List<TeacherListItem> content = summaries.getContent().stream()
				.map(summary -> new TeacherListItem(
						summary.id(), summary.firstName(), summary.lastName(), summary.email(),
						summary.degreeCode(), summary.degreeName(),
						summary.unitId(), summary.unitName(), summary.positionName(),
						summary.active()))
				.toList();

		return Paging.response(summaries, content);
	}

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
			throw ApplicationException.alreadyInState("teacher", active ? "active" : "inactive");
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
				.orElseThrow(() -> ApplicationException.notFound("teacher"));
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
					throw ApplicationException.alreadyExists("teacher", "email");
				});
		if (normalizedUsosId != null) {
			teacherRepository.findByUsosId(normalizedUsosId)
					.filter(other -> !other.getId().equals(currentId))
					.ifPresent(other -> {
						throw ApplicationException.alreadyExists("teacher", "USOS id");
					});
		}
	}

	private static String normalizeEmail(String email) {
		return email.trim().toLowerCase(Locale.ROOT);
	}
}
