package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.PageResponse;
import pl.pb.tas.teaching_allocation_system.models.TeacherWorkloadListItem;
import pl.pb.tas.teaching_allocation_system.models.TeacherWorkloadResponse;
import pl.pb.tas.teaching_allocation_system.models.WorkloadAssignmentItem;
import pl.pb.tas.teaching_allocation_system.models.WorkloadHours;
import pl.pb.tas.teaching_allocation_system.models.WorkloadSummary;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicYear;
import pl.pb.tas.teaching_allocation_system.models.entities.ClassGroup;
import pl.pb.tas.teaching_allocation_system.models.entities.Employment;
import pl.pb.tas.teaching_allocation_system.models.entities.OrganizationalUnit;
import pl.pb.tas.teaching_allocation_system.models.entities.Teacher;
import pl.pb.tas.teaching_allocation_system.models.entities.TeacherPensum;
import pl.pb.tas.teaching_allocation_system.models.entities.TeachingAssignment;
import pl.pb.tas.teaching_allocation_system.models.enums.AssignmentStatus;
import pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType;
import pl.pb.tas.teaching_allocation_system.models.enums.WorkloadStatus;
import pl.pb.tas.teaching_allocation_system.models.enums.WorkloadVariant;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicYearRepository;
import pl.pb.tas.teaching_allocation_system.repositories.EmploymentRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherPensumRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeachingAssignmentRepository;
import pl.pb.tas.teaching_allocation_system.repositories.WorkloadRepository;
import pl.pb.tas.teaching_allocation_system.repositories.WorkloadRepository.VariantSums;
import pl.pb.tas.teaching_allocation_system.repositories.WorkloadRepository.WorkloadRow;

/**
 * Teaching workload compared with the effective pensum (SF-44). Nothing is stored: sums and
 * statuses are calculated on every read. Weighted hours are compared with the pensum; the
 * status of each variant (APPROVED, PLANNED) is returned.
 */
@Service
@Transactional(readOnly = true)
public class WorkloadService {

	static final int DEFAULT_SIZE = 20;
	static final int MAX_SIZE = 100;

	private final TeacherRepository teacherRepository;
	private final AcademicYearRepository academicYearRepository;
	private final TeachingAssignmentRepository assignmentRepository;
	private final TeacherPensumRepository pensumRepository;
	private final EmploymentRepository employmentRepository;
	private final WorkloadRepository workloadRepository;
	private final Clock clock;

	public WorkloadService(TeacherRepository teacherRepository,
			AcademicYearRepository academicYearRepository,
			TeachingAssignmentRepository assignmentRepository,
			TeacherPensumRepository pensumRepository,
			EmploymentRepository employmentRepository,
			WorkloadRepository workloadRepository,
			Clock clock) {
		this.teacherRepository = teacherRepository;
		this.academicYearRepository = academicYearRepository;
		this.assignmentRepository = assignmentRepository;
		this.pensumRepository = pensumRepository;
		this.employmentRepository = employmentRepository;
		this.workloadRepository = workloadRepository;
		this.clock = clock;
	}

	/** Workload of one teacher with the assignments it comes from. */
	public TeacherWorkloadResponse getTeacherWorkload(long teacherId, long academicYearId) {
		Teacher teacher = teacherRepository.findById(teacherId)
				.orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND,
						"Teacher " + teacherId + " does not exist."));
		AcademicYear year = requireYear(academicYearId);

		List<TeachingAssignment> assignments = assignmentRepository
				.findByTeacherAndAcademicYear(teacherId, academicYearId, AssignmentStatus.CANCELLED);
		List<WorkloadCalculator.Entry> entries = assignments.stream()
				.map(WorkloadService::toEntry)
				.toList();
		Optional<TeacherPensum> pensum = pensumRepository.findByTeacherIdAndAcademicYearId(teacherId, academicYearId);
		BigDecimal effective = pensum.map(TeacherPensum::getEffectiveHours).orElse(null);
		Instant calculatedAt = pensum.map(TeacherPensum::getCalculatedAt).orElse(null);
		Optional<OrganizationalUnit> unit = currentPrimaryUnit(teacherId, LocalDate.now(clock));

		return new TeacherWorkloadResponse(
				teacher.getId(),
				teacher.getFirstName(),
				teacher.getLastName(),
				teacher.isActive(),
				unit.map(OrganizationalUnit::getId).orElse(null),
				unit.map(OrganizationalUnit::getName).orElse(null),
				year.getId(),
				year.getLabel(),
				effective,
				calculatedAt,
				WorkloadCalculator.summarize(entries, WorkloadVariant.APPROVED, effective),
				WorkloadCalculator.summarize(entries, WorkloadVariant.PLANNED, effective),
				assignments.stream().map(WorkloadService::toItem).toList());
	}

	/**
	 * Paged workload list of an academic year. status filters by the status of the given
	 * variant (PLANNED by default); the order is fixed (last name, first name, id).
	 */
	public PageResponse<TeacherWorkloadListItem> getYearWorkloads(long academicYearId, Long unitId,
			WorkloadStatus status, WorkloadVariant variant, int page, Integer size) {
		requireYear(academicYearId);
		if (page < 0) {
			throw ApplicationException.invalidField("page", "Min", "page must be greater than or equal to 0");
		}
		int resolvedSize = size == null ? DEFAULT_SIZE : size;
		if (resolvedSize < 1 || resolvedSize > MAX_SIZE) {
			throw ApplicationException.invalidField("size", "Range", "size must be between 1 and " + MAX_SIZE);
		}
		WorkloadVariant resolvedVariant = variant == null ? WorkloadVariant.PLANNED : variant;

		WorkloadRepository.WorkloadPage result = workloadRepository.findWorkloads(
				academicYearId, LocalDate.now(clock), unitId, status, resolvedVariant, page, resolvedSize);
		int totalPages = (int) Math.ceil((double) result.totalElements() / resolvedSize);
		return new PageResponse<>(
				result.content().stream().map(WorkloadService::toListItem).toList(),
				page, resolvedSize, result.totalElements(), totalPages);
	}

	/** Unit of the PRIMARY employment in force on the day (the oldest one if data overlaps). */
	private Optional<OrganizationalUnit> currentPrimaryUnit(long teacherId, LocalDate today) {
		return employmentRepository.findByTeacherIdAndEmploymentType(teacherId, EmploymentType.PRIMARY).stream()
				.filter(e -> e.isActiveOn(today))
				.min(Comparator.comparing(Employment::getId))
				.map(Employment::getUnit);
	}

	private AcademicYear requireYear(long id) {
		return academicYearRepository.findById(id)
				.orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND,
						"Academic year " + id + " does not exist."));
	}

	private static WorkloadCalculator.Entry toEntry(TeachingAssignment a) {
		ClassGroup group = a.getClassGroup();
		return new WorkloadCalculator.Entry(
				group.getOffering().getSemester().getTerm(),
				group.getHours(),
				a.getSharePercent(),
				group.getClassType().getHourWeight(),
				a.getStatus());
	}

	private static WorkloadAssignmentItem toItem(TeachingAssignment a) {
		ClassGroup group = a.getClassGroup();
		return new WorkloadAssignmentItem(
				a.getId(),
				group.getId(),
				group.getOffering().getSemester().getTerm(),
				group.getOffering().getCourse().getCode(),
				group.getOffering().getCourse().getName(),
				group.getClassType().getCode(),
				group.getClassType().getHourWeight(),
				group.getGroupCode(),
				group.getHours(),
				a.getSharePercent(),
				WorkloadCalculator.hours(group.getHours(), a.getSharePercent()),
				WorkloadCalculator.weightedHours(group.getHours(), a.getSharePercent(), group.getClassType().getHourWeight()),
				a.getStatus());
	}

	private static TeacherWorkloadListItem toListItem(WorkloadRow row) {
		return new TeacherWorkloadListItem(
				row.teacherId(),
				row.firstName(),
				row.lastName(),
				row.active(),
				row.unitId(),
				row.unitName(),
				row.effectivePensumHours(),
				row.pensumCalculatedAt(),
				toSummary(row.approved(), row.effectivePensumHours()),
				toSummary(row.planned(), row.effectivePensumHours()));
	}

	private static WorkloadSummary toSummary(VariantSums sums, BigDecimal pensum) {
		return new WorkloadSummary(
				new WorkloadHours(sums.rawWinter(), sums.rawSummer(), sums.rawYear()),
				new WorkloadHours(sums.weightedWinter(), sums.weightedSummer(), sums.weightedYear()),
				WorkloadCalculator.difference(sums.weightedYear(), pensum),
				sums.status());
	}
}
