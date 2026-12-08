package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import pl.pb.tas.teaching_allocation_system.models.WorkloadHours;
import pl.pb.tas.teaching_allocation_system.models.WorkloadSummary;
import pl.pb.tas.teaching_allocation_system.models.enums.AssignmentStatus;
import pl.pb.tas.teaching_allocation_system.models.enums.Term;
import pl.pb.tas.teaching_allocation_system.models.enums.WorkloadStatus;
import pl.pb.tas.teaching_allocation_system.models.enums.WorkloadVariant;

/**
 * Workload arithmetic of SF-44, without database access:
 * <ul>
 * <li>hours = group hours x share / 100;</li>
 * <li>weighted hours = hours x class type weight;</li>
 * <li>sums are exact (products, then one division by 100) and rounded to 0.01 at the end;</li>
 * <li>the status compares weighted yearly hours with the effective pensum, MET within 0.01 h.</li>
 * </ul>
 * The workload list (WorkloadRepository) uses the same formulas in SQL.
 */
public final class WorkloadCalculator {

	static final BigDecimal TOLERANCE = new BigDecimal("0.01");
	private static final BigDecimal HUNDRED = new BigDecimal("100");
	private static final int SCALE = 2;

	private WorkloadCalculator() {
	}

	/** One non-cancelled assignment reduced to what the workload needs. */
	public record Entry(Term term, BigDecimal groupHours, BigDecimal sharePercent, BigDecimal hourWeight,
			AssignmentStatus status) {
	}

	public static WorkloadSummary summarize(List<Entry> entries, WorkloadVariant variant, BigDecimal effectivePensum) {
		BigDecimal rawWinter = BigDecimal.ZERO;
		BigDecimal rawSummer = BigDecimal.ZERO;
		BigDecimal weightedWinter = BigDecimal.ZERO;
		BigDecimal weightedSummer = BigDecimal.ZERO;

		for (Entry entry : entries) {
			if (!counts(entry.status(), variant)) {
				continue;
			}
			BigDecimal raw = entry.groupHours().multiply(entry.sharePercent());
			BigDecimal weighted = raw.multiply(entry.hourWeight());
			if (entry.term() == Term.WINTER) {
				rawWinter = rawWinter.add(raw);
				weightedWinter = weightedWinter.add(weighted);
			} else {
				rawSummer = rawSummer.add(raw);
				weightedSummer = weightedSummer.add(weighted);
			}
		}

		WorkloadHours hours = toHours(rawWinter, rawSummer);
		WorkloadHours weightedHours = toHours(weightedWinter, weightedSummer);
		return new WorkloadSummary(hours, weightedHours,
				difference(weightedHours.year(), effectivePensum),
				status(weightedHours.year(), effectivePensum));
	}

	/** Hours of one assignment: group hours x share / 100. */
	public static BigDecimal hours(BigDecimal groupHours, BigDecimal sharePercent) {
		return round(groupHours.multiply(sharePercent).divide(HUNDRED));
	}

	/** Weighted hours of one assignment: group hours x share / 100 x weight. */
	public static BigDecimal weightedHours(BigDecimal groupHours, BigDecimal sharePercent, BigDecimal hourWeight) {
		return round(groupHours.multiply(sharePercent).multiply(hourWeight).divide(HUNDRED));
	}

	/** Weighted yearly hours - pensum, null without a pensum snapshot. */
	public static BigDecimal difference(BigDecimal weightedYear, BigDecimal effectivePensum) {
		return effectivePensum == null ? null : weightedYear.subtract(effectivePensum).setScale(SCALE, RoundingMode.HALF_UP);
	}

	public static WorkloadStatus status(BigDecimal weightedYear, BigDecimal effectivePensum) {
		if (effectivePensum == null) {
			return WorkloadStatus.NO_PENSUM;
		}
		BigDecimal difference = weightedYear.subtract(effectivePensum);
		if (difference.abs().compareTo(TOLERANCE) <= 0) {
			return WorkloadStatus.MET;
		}
		return difference.signum() < 0 ? WorkloadStatus.UNDER : WorkloadStatus.OVER;
	}

	private static boolean counts(AssignmentStatus status, WorkloadVariant variant) {
		return switch (status) {
			case APPROVED -> true;
			case DRAFT -> variant == WorkloadVariant.PLANNED;
			case CANCELLED -> false;
		};
	}

	/** Sums of (hours x share) are divided by 100 only here, so the division is exact. */
	private static WorkloadHours toHours(BigDecimal winterTimes100, BigDecimal summerTimes100) {
		return new WorkloadHours(
				round(winterTimes100.divide(HUNDRED)),
				round(summerTimes100.divide(HUNDRED)),
				round(winterTimes100.add(summerTimes100).divide(HUNDRED)));
	}

	private static BigDecimal round(BigDecimal value) {
		return value.setScale(SCALE, RoundingMode.HALF_UP);
	}
}
