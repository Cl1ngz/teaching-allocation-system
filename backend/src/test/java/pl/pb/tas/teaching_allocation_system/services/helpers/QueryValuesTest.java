package pl.pb.tas.teaching_allocation_system.services.helpers;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class QueryValuesTest {

	@Test
	void blankToNull() {
		assertThat(QueryValues.blankToNull(null)).isNull();
		assertThat(QueryValues.blankToNull("   ")).isNull();
		assertThat(QueryValues.blankToNull("  USOS-1 ")).isEqualTo("USOS-1");
	}

	@Test
	void searchPattern() {
		assertThat(QueryValues.searchPattern(null)).isNull();
		assertThat(QueryValues.searchPattern(" ")).isNull();
		assertThat(QueryValues.searchPattern("  KoWaL ")).isEqualTo("%kowal%");
	}
}
