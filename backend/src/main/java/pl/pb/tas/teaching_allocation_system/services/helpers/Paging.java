package pl.pb.tas.teaching_allocation_system.services.helpers;

import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.models.PageResponse;

/** Page and size of list endpoints, the same rules everywhere (SF-55). */
public final class Paging {

	public static final int DEFAULT_SIZE = 20;
	public static final int MAX_SIZE = 100;

	private Paging() {
	}

	/**
	 * Checks page and size and returns the size to use (20 when not given).
	 *
	 * @throws ApplicationException 400 for the {@code page} field (Min) or the {@code size} field (Range)
	 */
	public static int resolveSize(int page, Integer size) {
		if (page < 0) {
			throw ApplicationException.invalidField("page", "Min", "page must be greater than or equal to 0");
		}
		int resolved = size == null ? DEFAULT_SIZE : size;
		if (resolved < 1 || resolved > MAX_SIZE) {
			throw ApplicationException.invalidField("size", "Range", "size must be between 1 and " + MAX_SIZE);
		}
		return resolved;
	}

	/** Checked page request, see {@link #resolveSize}. */
	public static PageRequest pageRequest(int page, Integer size, Sort sort) {
		return PageRequest.of(page, resolveSize(page, size), sort);
	}

	/** Response with the page's own content. */
	public static <T> PageResponse<T> response(Page<T> page) {
		return response(page, page.getContent());
	}

	/** Response with the content already mapped from the page's rows. */
	public static <T> PageResponse<T> response(Page<?> page, List<T> content) {
		return new PageResponse<>(content, page.getNumber(), page.getSize(),
				page.getTotalElements(), page.getTotalPages());
	}
}
