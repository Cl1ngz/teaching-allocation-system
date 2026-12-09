package pl.pb.tas.teaching_allocation_system.services;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.CreateSpecializationRequest;
import pl.pb.tas.teaching_allocation_system.models.SpecializationResponse;
import pl.pb.tas.teaching_allocation_system.models.TeacherSpecializationItem;
import pl.pb.tas.teaching_allocation_system.models.TeacherSpecializationRequest;
import pl.pb.tas.teaching_allocation_system.models.UpdateSpecializationRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.Specialization;
import pl.pb.tas.teaching_allocation_system.models.entities.Teacher;
import pl.pb.tas.teaching_allocation_system.models.entities.TeacherSpecialization;
import pl.pb.tas.teaching_allocation_system.repositories.SpecializationRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherSpecializationRepository;

/**
 * Management of teaching specializations dictionary and teacher competence assignments (SF-48).
 */
@Service
@Transactional(readOnly = true)
public class SpecializationService {

	static final Sort SPECIALIZATIONS_ORDER = Sort.by(Sort.Order.asc("name"), Sort.Order.asc("id"));

	private final SpecializationRepository specializationRepository;
	private final TeacherRepository teacherRepository;
	private final TeacherSpecializationRepository teacherSpecializationRepository;

	public SpecializationService(SpecializationRepository specializationRepository,
			TeacherRepository teacherRepository,
			TeacherSpecializationRepository teacherSpecializationRepository) {
		this.specializationRepository = specializationRepository;
		this.teacherRepository = teacherRepository;
		this.teacherSpecializationRepository = teacherSpecializationRepository;
	}

	public List<SpecializationResponse> getSpecializations() {
		return specializationRepository.findAll(SPECIALIZATIONS_ORDER).stream()
				.map(SpecializationService::toResponse)
				.toList();
	}

	public SpecializationResponse getSpecialization(long id) {
		return toResponse(requireSpecialization(id));
	}

	@Transactional
	public SpecializationResponse createSpecialization(CreateSpecializationRequest request) {
		String code = request.code().trim();
		assertUniqueCode(null, code);

		Specialization specialization = new Specialization(code, request.name().trim());
		specialization.setDescription(blankToNull(request.description()));
		return toResponse(specializationRepository.saveAndFlush(specialization));
	}

	@Transactional
	public SpecializationResponse updateSpecialization(long id, UpdateSpecializationRequest request) {
		Specialization specialization = requireSpecialization(id);
		String code = request.code().trim();
		assertUniqueCode(id, code);

		specialization.setCode(code);
		specialization.setName(request.name().trim());
		specialization.setDescription(blankToNull(request.description()));
		return toResponse(specializationRepository.saveAndFlush(specialization));
	}

	public List<TeacherSpecializationItem> getTeacherSpecializations(long teacherId) {
		if (!teacherRepository.existsById(teacherId)) {
			throw new ApplicationException(ErrorCode.NOT_FOUND, "Teacher " + teacherId + " does not exist.");
		}
		return teacherSpecializationRepository
				.findWithSpecializationByTeacherIdOrderBySpecializationNameAsc(teacherId).stream()
				.map(SpecializationService::toTeacherItem)
				.toList();
	}

	@Transactional
	public List<TeacherSpecializationItem> replaceTeacherSpecializations(
			long teacherId, List<TeacherSpecializationRequest> requests) {
		Teacher teacher = teacherRepository.findById(teacherId)
				.orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND,
						"Teacher " + teacherId + " does not exist."));

		Set<Long> seenIds = new HashSet<>();
		List<TeacherSpecialization> replacement = new ArrayList<>(requests.size());
		for (TeacherSpecializationRequest item : requests) {
			if (!seenIds.add(item.specializationId())) {
				throw ApplicationException.invalidField("specializationId", "UniqueSpecialization",
						"each specialization may appear at most once");
			}
			Specialization specialization = specializationRepository.findById(item.specializationId())
					.orElseThrow(() -> ApplicationException.invalidField("specializationId", "Exists",
							"specialization does not exist"));
			replacement.add(new TeacherSpecialization(teacher, specialization, item.level()));
		}

		teacherSpecializationRepository.deleteByTeacherId(teacherId);
		teacherSpecializationRepository.flush();
		if (!replacement.isEmpty()) {
			teacherSpecializationRepository.saveAllAndFlush(replacement);
		}
		return replacement.stream()
				.map(SpecializationService::toTeacherItem)
				.sorted(Comparator.comparing(TeacherSpecializationItem::name)
						.thenComparing(TeacherSpecializationItem::specializationId))
				.toList();
	}

	private Specialization requireSpecialization(long id) {
		return specializationRepository.findById(id)
				.orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND,
						"Specialization " + id + " does not exist."));
	}

	private void assertUniqueCode(Long currentId, String code) {
		specializationRepository.findByCodeIgnoreCase(code)
				.filter(other -> !other.getId().equals(currentId))
				.ifPresent(other -> {
					throw new ApplicationException(ErrorCode.CONFLICT,
							"Specialization with code " + code + " already exists.");
				});
	}

	private static String blankToNull(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.trim();
	}

	private static SpecializationResponse toResponse(Specialization s) {
		return new SpecializationResponse(s.getId(), s.getCode(), s.getName(), s.getDescription());
	}

	public static TeacherSpecializationItem toTeacherItem(TeacherSpecialization ts) {
		Specialization s = ts.getSpecialization();
		return new TeacherSpecializationItem(s.getId(), s.getCode(), s.getName(), ts.getLevel());
	}
}
