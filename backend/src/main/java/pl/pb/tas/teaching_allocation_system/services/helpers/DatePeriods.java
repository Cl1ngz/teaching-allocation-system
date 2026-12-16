package pl.pb.tas.teaching_allocation_system.services.helpers;

import java.time.LocalDate;

/**
 * Date periods with both ends included; a null end means the period has no end (SF-55).
 * One shared implementation instead of a copy in each service (formerly periodsOverlap).
 */
public final class DatePeriods {

	private DatePeriods() {
	}

	/** Whether [fromA, toA] and [fromB, toB] have at least one day in common. */
	public static boolean overlap(LocalDate fromA, LocalDate toA, LocalDate fromB, LocalDate toB) {
		boolean aEndsBeforeB = toA != null && toA.isBefore(fromB);
		boolean bEndsBeforeA = toB != null && toB.isBefore(fromA);
		return !aEndsBeforeB && !bEndsBeforeA;
	}

	/** Whether the day lies in [from, to]. */
	public static boolean contains(LocalDate from, LocalDate to, LocalDate day) {
		return !day.isBefore(from) && (to == null || !day.isAfter(to));
	}
}
