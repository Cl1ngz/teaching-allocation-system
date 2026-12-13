package pl.pb.tas.teaching_allocation_system.services.helpers;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SortParserTest {

	private static final Map<String, String> COLUMNS = Map.of("name", "c.name", "ects", "c.ects");
	private static final Sort DEFAULT = Sort.by(Sort.Order.asc("c.id"));

	@Test
	@DisplayName("No sort gives the default order")
	void defaultSort() {
		assertThat(SortParser.parse(null, COLUMNS, DEFAULT)).isEqualTo(DEFAULT);
		assertThat(SortParser.parse(new String[0], COLUMNS, DEFAULT)).isEqualTo(DEFAULT);
	}

	@Test
	@DisplayName("field:direction maps the field to its property; the direction is optional and case-insensitive")
	void parsesFieldsAndDirections() {
		Sort sort = SortParser.parse(new String[]{"name:desc", "ects", " ects : ASC "}, COLUMNS, DEFAULT);

		assertThat(sort).isEqualTo(Sort.by(Sort.Order.desc("c.name"), Sort.Order.asc("c.ects"), Sort.Order.asc("c.ects")));
	}

	@Test
	@DisplayName("Unknown or empty field is a field error on sort (SortValidColumn)")
	void rejectsUnknownField() {
		for (String value : new String[]{"secret:asc", "", ":asc", "name,asc"}) {
			assertThatThrownBy(() -> SortParser.parse(new String[]{value}, COLUMNS, DEFAULT))
					.as(value)
					.isInstanceOfSatisfying(ApplicationException.class, ex -> {
						assertThat(ex.getFieldErrors()).hasSize(1);
						assertThat(ex.getFieldErrors().getFirst().field()).isEqualTo("sort");
						assertThat(ex.getFieldErrors().getFirst().code()).isEqualTo("SortValidColumn");
					});
		}
	}

	@Test
	@DisplayName("Direction other than asc/desc is a field error on sort (AllowedValues)")
	void rejectsUnknownDirection() {
		for (String value : new String[]{"name:up", "name:", "name:asc:desc"}) {
			assertThatThrownBy(() -> SortParser.parse(new String[]{value}, COLUMNS, DEFAULT))
					.as(value)
					.isInstanceOfSatisfying(ApplicationException.class, ex ->
							assertThat(ex.getFieldErrors().getFirst().code()).isEqualTo("AllowedValues"));
		}
	}
}
