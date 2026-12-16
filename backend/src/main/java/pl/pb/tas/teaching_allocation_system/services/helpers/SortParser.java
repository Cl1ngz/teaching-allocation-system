package pl.pb.tas.teaching_allocation_system.services.helpers;

import java.util.Locale;
import java.util.Map;

import org.springframework.data.domain.Sort;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;

/**
 * Parses the {@code sort} query parameter of list endpoints (SF-55).
 *
 * <p>Each value is {@code field} or {@code field:direction}, with direction {@code asc} (default) or
 * {@code desc}, e.g. {@code name:asc}. Several fields: repeat the parameter
 * ({@code ?sort=name:asc&sort=ects:desc}) or separate them with commas ({@code ?sort=name:asc,ects:desc});
 * Spring splits comma-separated values into separate array elements, which is why the field and the
 * direction are separated by a colon.
 */
public final class SortParser {

	private SortParser() {
	}

	/**
	 * @param sort        values of the sort parameter; null or empty gives {@code defaultSort}
	 * @param columns     field name used in the API mapped to the property to sort by in the query
	 * @param defaultSort order used when no sort is given
	 * @return the order to pass to the repository
	 * @throws ApplicationException 400 for the {@code sort} field: unknown field (SortValidColumn)
	 *                              or a direction other than asc/desc (AllowedValues)
	 */
	public static Sort parse(String[] sort, Map<String, String> columns, Sort defaultSort) {
		if (sort == null || sort.length == 0) {
			return defaultSort;
		}
		Sort result = Sort.unsorted();
		for (String value : sort) {
			result = result.and(parseOne(value, columns));
		}
		return result;
	}

	private static Sort parseOne(String value, Map<String, String> columns) {
		String text = value == null ? "" : value.trim();
		int colon = text.indexOf(':');
		String field = colon < 0 ? text : text.substring(0, colon).trim();
		String property = columns.get(field);
		if (property == null) {
			throw ApplicationException.invalidField("sort", "SortValidColumn", "unsupported sort field");
		}
		if (colon < 0) {
			return Sort.by(Sort.Direction.ASC, property);
		}
		String direction = text.substring(colon + 1).trim().toLowerCase(Locale.ROOT);
		return switch (direction) {
			case "asc" -> Sort.by(Sort.Direction.ASC, property);
			case "desc" -> Sort.by(Sort.Direction.DESC, property);
			default -> throw ApplicationException.invalidField("sort", "AllowedValues",
					"sort direction must be asc or desc");
		};
	}
}
