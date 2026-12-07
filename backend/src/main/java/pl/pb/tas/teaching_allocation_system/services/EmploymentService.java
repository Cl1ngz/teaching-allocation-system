package pl.pb.tas.teaching_allocation_system.services;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.CreateEmploymentRequest;
import pl.pb.tas.teaching_allocation_system.models.EndEmploymentRequest;
import pl.pb.tas.teaching_allocation_system.models.TeacherEmploymentItem;
import pl.pb.tas.teaching_allocation_system.models.UpdateEmploymentRequest;
import pl.pb.tas.teaching_allocation_system.models.entities.Employment;
import pl.pb.tas.teaching_allocation_system.models.entities.OrganizationalUnit;
import pl.pb.tas.teaching_allocation_system.models.entities.Position;
import pl.pb.tas.teaching_allocation_system.models.entities.Teacher;
import pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType;
import pl.pb.tas.teaching_allocation_system.repositories.EmploymentRepository;
import pl.pb.tas.teaching_allocation_system.repositories.OrganizationalUnitRepository;
import pl.pb.tas.teaching_allocation_system.repositories.PositionRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherRepository;

/**
 * Management of teacher employments (unit, position, staff group, FTE and validity period).
 */
@Service
@Transactional(readOnly = true)
public class EmploymentService {

	private final EmploymentRepository employmentRepository;
	private final TeacherRepository teacherRepository;
	private final OrganizationalUnitRepository unitRepository;
	private final PositionRepository positionRepository;
	private final Clock clock;

	public EmploymentService(EmploymentRepository employmentRepository,
			TeacherRepository teacherRepository,
			OrganizationalUnitRepository unitRepository,
			PositionRepository positionRepository,
			Clock clock) {
		this.employmentRepository = employmentRepository;
		this.teacherRepository = teacherRepository;
		this.unitRepository = unitRepository;
		this.positionRepository = positionRepository;
		this.clock = clock;
	}
	
		public TeacherEmploymentItem getEmployment(long id) {
		return toItem(requireEmployment(id), LocalDate.now(clock));
	}

	public List<TeacherEmploymentItem> getTeacherEmployments(long teacherId) {
		requireTeacher(teacherId);
		LocalDate today = LocalDate.now(clock);
		return employmentRepository.findByTeacherIdOrderByValidFromDesc(teacherId).stream()
				.map(e -> toItem(e, today))
				.toList();
	}

	@Transactional
	public TeacherEmploymentItem createEmployment(long teacherId, CreateEmploymentRequest request) {
		Teacher teacher = requireTeacher(teacherId);
		validatePeriod(request.validFrom(), request.validTo());
		OrganizationalUnit unit = requireActiveUnit(request.unitId());
		Position position = requirePosition(request.positionId());
		assertNoPrimaryOverlap(teacherId, null, request.employmentType(), request.validFrom(), request.validTo());

		Employment saved = employmentRepository.save(new Employment(
				teacher,
				unit,
				position,
				request.employeeGroup(),
				request.employmentType(),
				request.fte(),
				request.validFrom(),
				request.validTo()));
		return toItem(saved, LocalDate.now(clock));
	}

	@Transactional
	public TeacherEmploymentItem updateEmployment(long id, UpdateEmploymentRequest request) {
		Employment employment = requireEmployment(id);
		validatePeriod(request.validFrom(), request.validTo());
		OrganizationalUnit unit = request.unitId().equals(employment.getUnit().getId())
				? employment.getUnit()
				: requireActiveUnit(request.unitId());
		Position position = requirePosition(request.positionId());
		assertNoPrimaryOverlap(
				employment.getTeacher().getId(), id, request.employmentType(), request.validFrom(), request.validTo());

		employment.setUnit(unit);
		employment.setPosition(position);
		employment.setEmployeeGroup(request.employeeGroup());
		employment.setEmploymentType(request.employmentType());
		employment.setFte(request.fte());
		employment.setValidFrom(request.validFrom());
		employment.setValidTo(request.validTo());

		Employment saved = employmentRepository.saveAndFlush(employment);
		return toItem(saved, LocalDate.now(clock));
	}

	@Transactional
	public TeacherEmploymentItem endEmployment(long id, EndEmploymentRequest request) {
		Employment employment = requireEmployment(id);
		validatePeriod(employment.getValidFrom(), request.validTo());
		assertNoPrimaryOverlap(
				employment.getTeacher().getId(),
				id,
				employment.getEmploymentType(),
				employment.getValidFrom(),
				request.validTo());

		employment.setValidTo(request.validTo());
		Employment saved = employmentRepository.saveAndFlush(employment);
		return toItem(saved, LocalDate.now(clock));
	}

	private Teacher requireTeacher(long id) {
		return teacherRepository.findById(id)
				.orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND,
						"Teacher " + id + " does not exist."));
	}

	private Employment requireEmployment(long id) {
		return employmentRepository.findWithDetailsById(id)
				.orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND,
						"Employment " + id + " does not exist."));
	}

	private OrganizationalUnit requireActiveUnit(Long unitId) {
		OrganizationalUnit unit = unitRepository.findById(unitId)
				.orElseThrow(() -> ApplicationException.invalidField("unitId", "Exists",
						"unit does not exist"));
		if (!unit.isActive()) {
			throw ApplicationException.invalidField("unitId", "ActiveUnit",
					"unit must be active");
		}
		return unit;
	}

	private Position requirePosition(Long positionId) {
		return positionRepository.findById(positionId)
				.orElseThrow(() -> ApplicationException.invalidField("positionId", "Exists",
						"position does not exist"));
	}

	private static void validatePeriod(LocalDate validFrom, LocalDate validTo) {
		if (validTo != null && validTo.isBefore(validFrom)) {
			throw ApplicationException.invalidField("validTo", "ValidPeriod",
					"validTo must be on or after validFrom");
		}
	}

	private void assertNoPrimaryOverlap(Long teacherId, Long excludeId, EmploymentType type,
			LocalDate validFrom, LocalDate validTo) {
		if (type != EmploymentType.PRIMARY) {
			return;
		}
		List<Employment> existingPrimary = employmentRepository
				.findByTeacherIdAndEmploymentType(teacherId, EmploymentType.PRIMARY);
		for (Employment other : existingPrimary) {
			if (other.getId().equals(excludeId)) {
				continue;
			}
			if (periodsOverlap(validFrom, validTo, other.getValidFrom(), other.getValidTo())) {
				throw new ApplicationException(ErrorCode.CONFLICT,
						"Teacher already has a PRIMARY employment in an overlapping period.");
			}
		}
	}

	/** Closed/open-ended date intervals [from1, to1] and [from2, to2] overlap when neither ends before the other starts. */
	private static boolean periodsOverlap(LocalDate from1, LocalDate to1, LocalDate from2, LocalDate to2) {
		return (to1 == null || !to1.isBefore(from2)) && (to2 == null || !to2.isBefore(from1));
	}

	private static TeacherEmploymentItem toItem(Employment e, LocalDate today) {
		return new TeacherEmploymentItem(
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
				e.isActiveOn(today));
	}
}
