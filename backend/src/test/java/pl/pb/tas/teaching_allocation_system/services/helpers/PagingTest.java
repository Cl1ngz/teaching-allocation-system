package pl.pb.tas.teaching_allocation_system.services.helpers;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.models.PageResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PagingTest {

	@Test
	@DisplayName("Size defaults to 20; page and size are checked")
	void resolvesAndChecksSize() {
		assertThat(Paging.resolveSize(0, null)).isEqualTo(20);
		assertThat(Paging.resolveSize(3, 100)).isEqualTo(100);

		assertFieldError(() -> Paging.resolveSize(-1, 20), "page", "Min");
		assertFieldError(() -> Paging.resolveSize(0, 0), "size", "Range");
		assertFieldError(() -> Paging.resolveSize(0, 101), "size", "Range");
	}

	@Test
	@DisplayName("Page request and response carry page, size, sort and totals")
	void requestAndResponse() {
		Sort sort = Sort.by("name");
		PageRequest request = Paging.pageRequest(1, 2, sort);
		assertThat(request.getPageNumber()).isEqualTo(1);
		assertThat(request.getPageSize()).isEqualTo(2);
		assertThat(request.getSort()).isEqualTo(sort);

		PageResponse<String> response = Paging.response(new PageImpl<>(List.of("a", "b"), request, 5));
		assertThat(response).isEqualTo(new PageResponse<>(List.of("a", "b"), 1, 2, 5, 3));

		PageResponse<Integer> mapped = Paging.response(new PageImpl<>(List.of("a", "b"), request, 5), List.of(1, 2));
		assertThat(mapped.content()).containsExactly(1, 2);
		assertThat(mapped.totalPages()).isEqualTo(3);
	}

	private static void assertFieldError(Runnable call, String field, String code) {
		assertThatThrownBy(call::run)
				.isInstanceOfSatisfying(ApplicationException.class, ex -> {
					assertThat(ex.getFieldErrors().getFirst().field()).isEqualTo(field);
					assertThat(ex.getFieldErrors().getFirst().code()).isEqualTo(code);
				});
	}
}
