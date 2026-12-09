package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.CreateTeacherDutyRequest;
import pl.pb.tas.teaching_allocation_system.models.TeacherDutyResponse;
import pl.pb.tas.teaching_allocation_system.models.UpdateTeacherDutyRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicYear;
import pl.pb.tas.teaching_allocation_system.models.entities.DutyType;
import pl.pb.tas.teaching_allocation_system.models.entities.Teacher;
import pl.pb.tas.teaching_allocation_system.models.entities.TeacherDuty;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicYearRepository;
import pl.pb.tas.teaching_allocation_system.repositories.DutyTypeRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherDutyRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherRepository;

/**
 * Management of additional teacher duties and pensum reductions (SF-47).
 */
@Service
@Transactional(readOnly = true)
public class TeacherDutyService {

	private final TeacherDutyRepository teacherDutyRepository;
	private final TeacherRepository teacherRepository;
	private final AcademicYearRepository academicYearRepository;
	private final DutyTypeRepository dutyTypeRepository;
	private final PensumService pensumService;

	public TeacherDutyService(TeacherDutyRepository teacherDutyRepository,
			TeacherRepository teacherRepository,
			AcademicYearRepository academicYearRepository,
			DutyTypeRepository dutyTypeRepository,
			PensumService pensumService) {
		this.teacherDutyRepository = teacherDutyRepository;
		this.teacherRepository = teacherRepository;
		this.academicYearRepository = academicYearRepository;
		this.dutyTypeRepository = dutyTypeRepository;
		this.pensumService = pensumService;
	}

	public List<TeacherDutyResponse> getTeacherDuties(long teacherId, Long academicYearId) {
		requireTeacher(teacherId);
		List<TeacherDuty> duties;
		if (academicYearId != null) {
			if (!academicYearRepository.existsById(academicYearId)) {
				throw new ApplicationException(ErrorCode.NOT_FOUND,
						"Academic year " + academicYearId + " does not exist.");
			}
			duties = teacherDutyRepository
					.findWithDetailsByTeacherIdAndAcademicYearIdOrderByIdAsc(teacherId, academicYearId);
		} else {
			duties = teacherDutyRepository
					.findWithDetailsByTeacherIdOrderByAcademicYearIdAscIdAsc(teacherId);
		}
		return duties.stream().map(TeacherDutyService::toResponse).toList();
	}

	public TeacherDutyResponse getDuty(long id) {
		return toResponse(requireDuty(id));
	}

	@Transactional
	public TeacherDutyResponse createDuty(long teacherId, CreateTeacherDutyRequest request) {
		Teacher teacher = requireTeacher(teacherId);
		AcademicYear year = requireAcademicYearForBody(request.academicYearId());
		DutyType dutyType = requireDutyType(request.dutyTypeId());
		BigDecimal reductionHours = resolveReductionHours(request.reductionHours(), dutyType);

		TeacherDuty duty = new TeacherDuty(teacher, year, dutyType, reductionHours);
		duty.setNote(blankToNull(request.note()));
		TeacherDuty saved = teacherDutyRepository.saveAndFlush(duty);

		pensumService.recalculateIfPossible(teacherId, year.getId());
		return toResponse(saved);
	}

	@Transactional
	public TeacherDutyResponse updateDuty(long id, UpdateTeacherDutyRequest request) {
		TeacherDuty duty = requireDuty(id);
		long previousYearId = duty.getAcademicYear().getId();
		AcademicYear year = requireAcademicYearForBody(request.academicYearId());
		DutyType dutyType = requireDutyType(request.dutyTypeId());
		BigDecimal reductionHours = resolveReductionHours(request.reductionHours(), dutyType);

		duty.setAcademicYear(year);
		duty.setDutyType(dutyType);
		duty.setReductionHours(reductionHours);
		duty.setNote(blankToNull(request.note()));
		TeacherDuty saved = teacherDutyRepository.saveAndFlush(duty);

		long teacherId = saved.getTeacher().getId();
		pensumService.recalculateIfPossible(teacherId, year.getId());
		if (previousYearId != year.getId()) {
			pensumService.recalculateIfPossible(teacherId, previousYearId);
		}
		return toResponse(saved);
	}

	@Transactional
	public void deleteDuty(long id) {
		TeacherDuty duty = requireDuty(id);
		long teacherId = duty.getTeacher().getId();
		long academicYearId = duty.getAcademicYear().getId();

		teacherDutyRepository.delete(duty);
		teacherDutyRepository.flush();
		pensumService.recalculateIfPossible(teacherId, academicYearId);
	}

	private Teacher requireTeacher(long id) {
		return teacherRepository.findById(id)
				.orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND,
						"Teacher " + id + " does not exist."));
	}

	private TeacherDuty requireDuty(long id) {
		return teacherDutyRepository.findWithDetailsById(id)
				.orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND,
						"Teacher duty " + id + " does not exist."));
	}

	private AcademicYear requireAcademicYearForBody(Long id) {
		return academicYearRepository.findById(id)
				.orElseThrow(() -> ApplicationException.invalidField("academicYearId", "Exists",
						"academic year does not exist"));
	}

	private DutyType requireDutyType(Long id) {
		return dutyTypeRepository.findById(id)
				.orElseThrow(() -> ApplicationException.invalidField("dutyTypeId", "Exists",
						"duty type does not exist"));
	}

	private static BigDecimal resolveReductionHours(BigDecimal requested, DutyType dutyType) {
		if (requested != null) {
			return requested;
		}
		if (dutyType.getDefaultReductionHours() != null) {
			return dutyType.getDefaultReductionHours();
		}
		throw ApplicationException.invalidField("reductionHours", "NotNull",
				"reductionHours is required for this duty type");
	}

	private static String blankToNull(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.trim();
	}

	private static TeacherDutyResponse toResponse(TeacherDuty duty) {
		return new TeacherDutyResponse(
				duty.getId(),
				duty.getTeacher().getId(),
				duty.getAcademicYear().getId(),
				duty.getAcademicYear().getLabel(),
				duty.getDutyType().getId(),
				duty.getDutyType().getCode(),
				duty.getDutyType().getName(),
				duty.getDutyType().getCategory(),
				duty.getReductionHours(),
				duty.getNote());
	}
}
