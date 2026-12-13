package pl.pb.tas.teaching_allocation_system.services.helpers;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DatePeriodsTest {

	private static final LocalDate JAN_1 = LocalDate.of(2027, 1, 1);
	private static final LocalDate JAN_31 = LocalDate.of(2027, 1, 31);
	private static final LocalDate FEB_1 = LocalDate.of(2027, 2, 1);
	private static final LocalDate FEB_28 = LocalDate.of(2027, 2, 28);

	@Test
	void overlap() {
		assertThat(DatePeriods.overlap(JAN_1, JAN_31, FEB_1, FEB_28)).isFalse();
		assertThat(DatePeriods.overlap(FEB_1, FEB_28, JAN_1, JAN_31)).isFalse();
		// Both ends are included: sharing one day is an overlap.
		assertThat(DatePeriods.overlap(JAN_1, FEB_1, FEB_1, FEB_28)).isTrue();
		// A null end means the period has no end.
		assertThat(DatePeriods.overlap(JAN_1, null, FEB_1, FEB_28)).isTrue();
		assertThat(DatePeriods.overlap(FEB_1, null, JAN_1, JAN_31)).isFalse();
		assertThat(DatePeriods.overlap(JAN_1, null, FEB_1, null)).isTrue();
	}

	@Test
	void contains() {
		assertThat(DatePeriods.contains(JAN_1, JAN_31, JAN_1)).isTrue();
		assertThat(DatePeriods.contains(JAN_1, JAN_31, JAN_31)).isTrue();
		assertThat(DatePeriods.contains(JAN_1, JAN_31, FEB_1)).isFalse();
		assertThat(DatePeriods.contains(FEB_1, null, FEB_28)).isTrue();
		assertThat(DatePeriods.contains(FEB_1, null, JAN_31)).isFalse();
	}
}
