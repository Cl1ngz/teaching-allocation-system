package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import pl.pb.tas.teaching_allocation_system.models.PensumEmploymentItem;
import pl.pb.tas.teaching_allocation_system.models.PensumWarning;
import pl.pb.tas.teaching_allocation_system.models.entities.Employment;
import pl.pb.tas.teaching_allocation_system.models.entities.PensumRule;
import pl.pb.tas.teaching_allocation_system.models.enums.PensumWarningType;

/**
 * Yearly pensum arithmetic (SF-40), without any database access:
 * <ul>
 * <li>each employment adds annualHours x fte x (days of the employment in the year / days of the year);</li>
 * <li>base hours are the sum, rounded to 0.01 (half up) only at the end;</li>
 * <li>reductions are cut down to the base hours.</li>
 * </ul>
 * Employments of one teacher do not overlap for the same type (EmploymentService), so a change
 * of position during the year gives two employments, each counted for its own days.
 */
public final class PensumCalculator {

	/** Precision of the intermediate values, before the final rounding. */
	private static final int SCALE = 10;
	private static final int HOURS_SCALE = 2;
	private static final int SHARE_SCALE = 4;

	private PensumCalculator() {
	}

	/** An employment with the pensum rule found for it; rule is null when none is in force. */
	public record EmploymentRule(Employment employment, PensumRule rule, LocalDate ruleDate) {
	}

	/** Result of the calculation, ready to be saved as a snapshot. */
	public record Result(BigDecimal baseHours, BigDecimal reductionHours,
			List<PensumEmploymentItem> employments, List<PensumWarning> warnings) {
	}

	/** Day on which the rule for an employment is looked up: the later of the year start and the employment start. */
	public static LocalDate ruleDate(LocalDate yearStart, Employment employment) {
		return employment.getValidFrom().isAfter(yearStart) ? employment.getValidFrom() : yearStart;
	}

	public static Result calculate(Long teacherId, LocalDate yearStart, LocalDate yearEnd,
			List<EmploymentRule> employments, BigDecimal requestedReductionHours) {
		BigDecimal yearDays = BigDecimal.valueOf(daysInclusive(yearStart, yearEnd));
		BigDecimal base = BigDecimal.ZERO;
		List<PensumEmploymentItem> items = new ArrayList<>();
		List<PensumWarning> warnings = new ArrayList<>();

		for (EmploymentRule entry : employments) {
			Employment employment = entry.employment();
			LocalDate from = later(employment.getValidFrom(), yearStart);
			LocalDate to = employment.getValidTo() == null ? yearEnd : earlier(employment.getValidTo(), yearEnd);
			if (to.isBefore(from)) {
				continue; // outside the year
			}
			BigDecimal days = BigDecimal.valueOf(daysInclusive(from, to));
			BigDecimal share = days.divide(yearDays, SCALE, RoundingMode.HALF_UP);

			PensumRule rule = entry.rule();
			BigDecimal hours = null;
			if (rule == null) {
				warnings.add(new PensumWarning(teacherId, employment.getId(), PensumWarningType.NO_PENSUM_RULE,
						"No pensum rule for position %s, group %s, employment %s on %s; employment skipped."
								.formatted(employment.getPosition().getCode(), employment.getEmployeeGroup(),
										employment.getEmploymentType(), entry.ruleDate())));
			} else {
				// Multiply before dividing, so a full year gives exactly annualHours x fte.
				hours = rule.getAnnualHours()
						.multiply(employment.getFte())
						.multiply(days)
						.divide(yearDays, SCALE, RoundingMode.HALF_UP);
				base = base.add(hours);
			}

			items.add(new PensumEmploymentItem(
					employment.getId(),
					employment.getPosition().getCode(),
					employment.getPosition().getName(),
					employment.getEmployeeGroup(),
					employment.getEmploymentType(),
					employment.getFte(),
					from,
					to,
					rule == null ? null : rule.getAnnualHours(),
					share.setScale(SHARE_SCALE, RoundingMode.HALF_UP),
					hours == null ? null : hours.setScale(HOURS_SCALE, RoundingMode.HALF_UP)));
		}

		BigDecimal baseHours = base.setScale(HOURS_SCALE, RoundingMode.HALF_UP);
		BigDecimal reductionHours = requestedReductionHours.setScale(HOURS_SCALE, RoundingMode.HALF_UP);
		if (reductionHours.compareTo(baseHours) > 0) {
			warnings.add(new PensumWarning(teacherId, null, PensumWarningType.REDUCTION_EXCEEDS_BASE,
					"Reductions (%s h) exceed the base pensum (%s h); cut down to %s h."
							.formatted(reductionHours, baseHours, baseHours)));
			reductionHours = baseHours;
		}
		return new Result(baseHours, reductionHours, List.copyOf(items), List.copyOf(warnings));
	}

	private static long daysInclusive(LocalDate from, LocalDate to) {
		return ChronoUnit.DAYS.between(from, to) + 1;
	}

	private static LocalDate later(LocalDate a, LocalDate b) {
		return a.isAfter(b) ? a : b;
	}

	private static LocalDate earlier(LocalDate a, LocalDate b) {
		return a.isBefore(b) ? a : b;
	}
}
