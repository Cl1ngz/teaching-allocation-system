package pl.pb.tas.teaching_allocation_system.services.helpers;

import java.util.Locale;

/** Common transformations of request values before they go to a query or an entity (SF-55). */
public final class QueryValues {

	private QueryValues() {
	}

	/** Trimmed text, or null when the value is null or blank (optional text fields). */
	public static String blankToNull(String value) {
		if (value == null || value.isBlank()) {
			return null;
		}
		return value.trim();
	}

	/**
	 * LIKE pattern for a case-insensitive "contains" search: {@code "  KoWaL "} gives {@code "%kowal%"}.
	 * Null when there is nothing to search for, so the query skips the filter.
	 */
	public static String searchPattern(String q) {
		String text = blankToNull(q);
		return text == null ? null : "%" + text.toLowerCase(Locale.ROOT) + "%";
	}
}
