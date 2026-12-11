package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.PensumRecalculationResult;
import pl.pb.tas.teaching_allocation_system.models.PensumWarning;
import pl.pb.tas.teaching_allocation_system.models.TeacherPensumResponse;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicYear;
import pl.pb.tas.teaching_allocation_system.models.entities.Employment;
import pl.pb.tas.teaching_allocation_system.models.entities.PensumRule;
import pl.pb.tas.teaching_allocation_system.models.entities.Teacher;
import pl.pb.tas.teaching_allocation_system.models.entities.TeacherDuty;
import pl.pb.tas.teaching_allocation_system.models.entities.TeacherPensum;
import pl.pb.tas.teaching_allocation_system.models.enums.EmployeeGroup;
import pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType;
import pl.pb.tas.teaching_allocation_system.models.enums.PensumWarningType;
import pl.pb.tas.teaching_allocation_system.repositories.AcademicYearRepository;
import pl.pb.tas.teaching_allocation_system.repositories.EmploymentRepository;
import pl.pb.tas.teaching_allocation_system.repositories.PensumRuleRepository;
import pl.pb.tas.teaching_allocation_system.repositories.PensumSnapshotRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherDutyRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherPensumRepository;
import pl.pb.tas.teaching_allocation_system.repositories.TeacherRepository;
import pl.pb.tas.teaching_allocation_system.services.PensumCalculator.EmploymentRule;

/**
 * Yearly pensum of teachers (SF-40): calculation from employments, pensum rules and duty
 * reductions, saved as a snapshot in teacher_pensums (one row per teacher and year).
 *
 * <p>The whole-year recalculation runs a fixed number of queries whatever the number of
 * teachers (SF-61): employments, pensum rules and duty reductions are each loaded once,
 * and all snapshots are written in one statement.</p>
 */
@Service
@Transactional(readOnly = true)
public class PensumService {

	private final TeacherRepository teacherRepository;
	private final AcademicYearRepository academicYearRepository;
	private final EmploymentRepository employmentRepository;
	private final PensumRuleRepository pensumRuleRepository;
	private final TeacherDutyRepository teacherDutyRepository;
	private final TeacherPensumRepository teacherPensumRepository;
	private final PensumSnapshotRepository pensumSnapshotRepository;
	private final Clock clock;

	public PensumService(TeacherRepository teacherRepository,
			AcademicYearRepository academicYearRepository,
			EmploymentRepository employmentRepository,
			PensumRuleRepository pensumRuleRepository,
			TeacherDutyRepository teacherDutyRepository,
			TeacherPensumRepository teacherPensumRepository,
			PensumSnapshotRepository pensumSnapshotRepository,
			Clock clock) {
		this.teacherRepository = teacherRepository;
		this.academicYearRepository = academicYearRepository;
		this.employmentRepository = employmentRepository;
		this.pensumRuleRepository = pensumRuleRepository;
		this.teacherDutyRepository = teacherDutyRepository;
		this.teacherPensumRepository = teacherPensumRepository;
		this.pensumSnapshotRepository = pensumSnapshotRepository;
		this.clock = clock;
	}

	/**
	 * Recalculates all active teachers. Missing rules and teachers without an employment
	 * in the year do not stop the run; they end up in the warnings.
	 */
	@Transactional
	public PensumRecalculationResult recalculateYear(long academicYearId) {
		AcademicYear year = requireYear(academicYearId);
		List<PensumWarning> warnings = new ArrayList<>();
		List<PensumSnapshotRepository.Row> rows = new ArrayList<>();

		Map<Long, List<Employment>> employmentsByTeacher = new LinkedHashMap<>();
		for (Employment employment : employmentRepository.findOverlappingForActiveTeachers(
				year.getStartDate(), year.getEndDate())) {
			employmentsByTeacher.computeIfAbsent(employment.getTeacher().getId(), key -> new ArrayList<>())
					.add(employment);
		}
		RuleBook rules = loadRules(year);
		Map<Long, BigDecimal> reductionsByTeacher = new HashMap<>();
		for (TeacherDutyRepository.TeacherReduction reduction
				: teacherDutyRepository.sumReductionsByTeacher(year.getId())) {
			reductionsByTeacher.put(reduction.getTeacherId(), reduction.getReductionHours());
		}

		for (Teacher teacher : teacherRepository.findByActiveTrueOrderByIdAsc()) {
			List<Employment> employments = employmentsByTeacher.getOrDefault(teacher.getId(), List.of());
			if (employments.isEmpty()) {
				warnings.add(noEmploymentWarning(teacher.getId(), year));
				continue;
			}
			PensumCalculator.Result result = calculate(teacher.getId(), year, employments, rules,
					reductionsByTeacher.getOrDefault(teacher.getId(), BigDecimal.ZERO));
			rows.add(new PensumSnapshotRepository.Row(teacher.getId(), result.baseHours(), result.reductionHours()));
			warnings.addAll(result.warnings());
		}
		pensumSnapshotRepository.upsertAll(year.getId(), rows, clock.instant());
		return new PensumRecalculationResult(year.getId(), year.getLabel(), rows.size(), List.copyOf(warnings));
	}

	/** Recalculates one teacher; 409 when the teacher has no employment in the year. */
	@Transactional
	public TeacherPensumResponse recalculateTeacher(long teacherId, long academicYearId) {
		Teacher teacher = requireTeacher(teacherId);
		AcademicYear year = requireYear(academicYearId);
		PensumCalculator.Result result = calculate(teacherId, year)
				.orElseThrow(() -> new ApplicationException(ErrorCode.CONFLICT,
						"Teacher " + teacherId + " has no employment in academic year " + year.getLabel()
								+ "; the pensum was not calculated."));
		TeacherPensum snapshot = saveSnapshot(teacher, year, result);
		return toResponse(snapshot, year, result, false);
	}

	/**
	 * Recalculates one teacher's snapshot if they have at least one employment in the year.
	 * Used when duties change so teachers without employments yet can still have duties recorded.
	 */
	@Transactional
	public void recalculateIfPossible(long teacherId, long academicYearId) {
		Teacher teacher = requireTeacher(teacherId);
		AcademicYear year = requireYear(academicYearId);
		calculate(teacherId, year).ifPresent(result -> saveSnapshot(teacher, year, result));
	}

	/**
	 * Saved snapshot with the breakdown calculated from the current data. When the current
	 * data gives other totals than the snapshot, the response is marked as stale.
	 */
	public TeacherPensumResponse getPensum(long teacherId, long academicYearId) {
		requireTeacher(teacherId);
		AcademicYear year = requireYear(academicYearId);
		TeacherPensum snapshot = teacherPensumRepository.findByTeacherIdAndAcademicYearId(teacherId, academicYearId)
				.orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND,
						"The pensum of teacher " + teacherId + " has not been calculated for academic year "
								+ year.getLabel() + "."));

		Optional<PensumCalculator.Result> current = calculate(teacherId, year);
		PensumCalculator.Result breakdown = current.orElseGet(() -> new PensumCalculator.Result(
				BigDecimal.ZERO.setScale(2), BigDecimal.ZERO.setScale(2), List.of(),
				List.of(noEmploymentWarning(teacherId, year))));
		boolean stale = current.isEmpty()
				|| breakdown.baseHours().compareTo(snapshot.getBaseHours()) != 0
				|| breakdown.reductionHours().compareTo(snapshot.getReductionHours()) != 0;
		return toResponse(snapshot, year, breakdown, stale);
	}

	/** One teacher: empty when the teacher has no employment overlapping the year. */
	private Optional<PensumCalculator.Result> calculate(Long teacherId, AcademicYear year) {
		List<Employment> employments = employmentRepository.findOverlapping(
				teacherId, year.getStartDate(), year.getEndDate());
		if (employments.isEmpty()) {
			return Optional.empty();
		}
		BigDecimal reductions = teacherDutyRepository.findByTeacherIdAndAcademicYearId(teacherId, year.getId())
				.stream()
				.map(TeacherDuty::getReductionHours)
				.reduce(BigDecimal.ZERO, BigDecimal::add);
		return Optional.of(calculate(teacherId, year, employments, loadRules(year), reductions));
	}

	private static PensumCalculator.Result calculate(Long teacherId, AcademicYear year, List<Employment> employments,
			RuleBook rules, BigDecimal reductions) {
		List<EmploymentRule> withRules = employments.stream()
				.map(employment -> {
					LocalDate ruleDate = PensumCalculator.ruleDate(year.getStartDate(), employment);
					return new EmploymentRule(employment, rules.inForce(employment, ruleDate), ruleDate);
				})
				.toList();
		return PensumCalculator.calculate(teacherId, year.getStartDate(), year.getEndDate(), withRules, reductions);
	}

	/** Every rule in force during the year, loaded with one query (SF-61). */
	private RuleBook loadRules(AcademicYear year) {
		return new RuleBook(pensumRuleRepository.findInForceDuring(year.getStartDate(), year.getEndDate()));
	}

	/**
	 * Pensum rules of one year grouped by position, employee group and employment type. Periods
	 * of one combination do not overlap (V12), so at most one rule is in force on a given day.
	 */
	private static final class RuleBook {

		private record Key(Long positionId, EmployeeGroup employeeGroup, EmploymentType employmentType) {
		}

		private final Map<Key, List<PensumRule>> rules = new HashMap<>();

		RuleBook(List<PensumRule> loaded) {
			for (PensumRule rule : loaded) {
				Key key = new Key(rule.getPosition().getId(), rule.getEmployeeGroup(), rule.getEmploymentType());
				rules.computeIfAbsent(key, ignored -> new ArrayList<>()).add(rule);
			}
		}

		/** Rule in force on the given day for the employment, or null when there is none. */
		PensumRule inForce(Employment employment, LocalDate date) {
			Key key = new Key(employment.getPosition().getId(), employment.getEmployeeGroup(),
					employment.getEmploymentType());
			return rules.getOrDefault(key, List.of()).stream()
					.filter(rule -> !rule.getValidFrom().isAfter(date)
							&& (rule.getValidTo() == null || !rule.getValidTo().isBefore(date)))
					.findFirst()
					.orElse(null);
		}
	}

	/** Insert or update of the single row for the teacher and year; effective_hours is read back after flush. */
	private TeacherPensum saveSnapshot(Teacher teacher, AcademicYear year, PensumCalculator.Result result) {
		TeacherPensum snapshot = teacherPensumRepository
				.findByTeacherIdAndAcademicYearId(teacher.getId(), year.getId())
				.orElse(null);
		if (snapshot == null) {
			snapshot = new TeacherPensum(teacher, year, result.baseHours(), result.reductionHours(), clock.instant());
		} else {
			snapshot.setBaseHours(result.baseHours());
			snapshot.setReductionHours(result.reductionHours());
			snapshot.setCalculatedAt(clock.instant());
		}
		return teacherPensumRepository.saveAndFlush(snapshot);
	}

	private static TeacherPensumResponse toResponse(TeacherPensum snapshot, AcademicYear year,
			PensumCalculator.Result breakdown, boolean stale) {
		return new TeacherPensumResponse(
				snapshot.getTeacher().getId(),
				year.getId(),
				year.getLabel(),
				snapshot.getBaseHours(),
				snapshot.getReductionHours(),
				snapshot.getEffectiveHours(),
				snapshot.getCalculatedAt(),
				stale,
				breakdown.employments(),
				breakdown.warnings());
	}

	private static PensumWarning noEmploymentWarning(Long teacherId, AcademicYear year) {
		return new PensumWarning(teacherId, null, PensumWarningType.NO_EMPLOYMENT,
				"No employment in academic year " + year.getLabel() + "; pensum not calculated.");
	}

	private Teacher requireTeacher(long id) {
		return teacherRepository.findById(id)
				.orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND,
						"Teacher " + id + " does not exist."));
	}

	private AcademicYear requireYear(long id) {
		return academicYearRepository.findById(id)
				.orElseThrow(() -> new ApplicationException(ErrorCode.NOT_FOUND,
						"Academic year " + id + " does not exist."));
	}
}
