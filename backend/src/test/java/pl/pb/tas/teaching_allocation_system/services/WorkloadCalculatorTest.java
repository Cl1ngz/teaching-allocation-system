package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import pl.pb.tas.teaching_allocation_system.models.WorkloadSummary;
import pl.pb.tas.teaching_allocation_system.models.enums.AssignmentStatus;
import pl.pb.tas.teaching_allocation_system.models.enums.Term;
import pl.pb.tas.teaching_allocation_system.models.enums.WorkloadStatus;
import pl.pb.tas.teaching_allocation_system.models.enums.WorkloadVariant;
import pl.pb.tas.teaching_allocation_system.services.WorkloadCalculator.Entry;

import static org.assertj.core.api.Assertions.assertThat;

/** Workload arithmetic of SF-44. */
class WorkloadCalculatorTest {

	@Test
	@DisplayName("Lecture 30 h, weight 1.0, share 50% gives 15 h; with weight 1.5 it gives 22.5 weighted hours")
	void weightedHours() {
		WorkloadSummary weightOne = summarize(List.of(entry(Term.WINTER, "30", "50", "1.00", AssignmentStatus.APPROVED)),
				WorkloadVariant.APPROVED, null);
		WorkloadSummary weightOneAndHalf = summarize(List.of(entry(Term.WINTER, "30", "50", "1.50", AssignmentStatus.APPROVED)),
				WorkloadVariant.APPROVED, null);

		assertThat(weightOne.hours().winter()).isEqualByComparingTo("15.00");
		assertThat(weightOne.weightedHours().winter()).isEqualByComparingTo("15.00");
		assertThat(weightOneAndHalf.hours().winter()).isEqualByComparingTo("15.00");
		assertThat(weightOneAndHalf.weightedHours().winter()).isEqualByComparingTo("22.50");
		assertThat(WorkloadCalculator.weightedHours(new BigDecimal("30"), new BigDecimal("50"), new BigDecimal("1.5")))
				.isEqualByComparingTo("22.50");
	}

	@Test
	@DisplayName("DRAFT counts in the planned variant only; CANCELLED counts nowhere")
	void variants() {
		List<Entry> entries = List.of(
				entry(Term.WINTER, "30", "100", "1.00", AssignmentStatus.APPROVED),
				entry(Term.WINTER, "20", "100", "1.00", AssignmentStatus.DRAFT),
				entry(Term.WINTER, "40", "100", "1.00", AssignmentStatus.CANCELLED));

		assertThat(summarize(entries, WorkloadVariant.APPROVED, null).hours().year()).isEqualByComparingTo("30.00");
		assertThat(summarize(entries, WorkloadVariant.PLANNED, null).hours().year()).isEqualByComparingTo("50.00");
	}

	@Test
	@DisplayName("Sums are kept per semester and for the whole year")
	void semesterSums() {
		WorkloadSummary summary = summarize(List.of(
				entry(Term.WINTER, "30", "50", "1.00", AssignmentStatus.APPROVED),
				entry(Term.SUMMER, "20", "100", "1.00", AssignmentStatus.APPROVED),
				entry(Term.SUMMER, "15", "100", "2.00", AssignmentStatus.APPROVED)),
				WorkloadVariant.APPROVED, null);

		assertThat(summary.hours().winter()).isEqualByComparingTo("15.00");
		assertThat(summary.hours().summer()).isEqualByComparingTo("35.00");
		assertThat(summary.hours().year()).isEqualByComparingTo("50.00");
		assertThat(summary.weightedHours().summer()).isEqualByComparingTo("50.00");
		assertThat(summary.weightedHours().year()).isEqualByComparingTo("65.00");
	}

	@Test
	@DisplayName("Teacher without assignments has 0 h and UNDER when the pensum is above 0")
	void noAssignments() {
		WorkloadSummary summary = summarize(List.of(), WorkloadVariant.PLANNED, new BigDecimal("240.00"));

		assertThat(summary.hours().year()).isEqualByComparingTo("0.00");
		assertThat(summary.difference()).isEqualByComparingTo("-240.00");
		assertThat(summary.status()).isEqualTo(WorkloadStatus.UNDER);
	}

	@Test
	@DisplayName("Status: MET within 0.01 h, UNDER and OVER outside it, NO_PENSUM without a snapshot")
	void statuses() {
		BigDecimal pensum = new BigDecimal("240.00");

		assertThat(WorkloadCalculator.status(new BigDecimal("239.99"), pensum)).isEqualTo(WorkloadStatus.MET);
		assertThat(WorkloadCalculator.status(new BigDecimal("240.01"), pensum)).isEqualTo(WorkloadStatus.MET);
		assertThat(WorkloadCalculator.status(new BigDecimal("239.98"), pensum)).isEqualTo(WorkloadStatus.UNDER);
		assertThat(WorkloadCalculator.status(new BigDecimal("240.02"), pensum)).isEqualTo(WorkloadStatus.OVER);
		assertThat(WorkloadCalculator.status(new BigDecimal("240.00"), null)).isEqualTo(WorkloadStatus.NO_PENSUM);
		assertThat(WorkloadCalculator.difference(new BigDecimal("250.00"), null)).isNull();
	}

	@Test
	@DisplayName("Weighted hours, not plain hours, are compared with the pensum")
	void weightedHoursDecideTheStatus() {
		// 30 h of lecture with weight 1.5 = 45 weighted hours against a pensum of 40.
		WorkloadSummary summary = summarize(List.of(entry(Term.WINTER, "30", "100", "1.50", AssignmentStatus.APPROVED)),
				WorkloadVariant.APPROVED, new BigDecimal("40.00"));

		assertThat(summary.hours().year()).isEqualByComparingTo("30.00");
		assertThat(summary.difference()).isEqualByComparingTo("5.00");
		assertThat(summary.status()).isEqualTo(WorkloadStatus.OVER);
	}

	@Test
	@DisplayName("Shares 33.33 + 33.33 + 33.34% of 10 h are summed exactly: 10.00 h")
	void roundingOnceAtTheEnd() {
		WorkloadSummary summary = summarize(List.of(
				entry(Term.WINTER, "10", "33.33", "1.00", AssignmentStatus.APPROVED),
				entry(Term.WINTER, "10", "33.33", "1.00", AssignmentStatus.APPROVED),
				entry(Term.WINTER, "10", "33.34", "1.00", AssignmentStatus.APPROVED)),
				WorkloadVariant.APPROVED, null);

		assertThat(summary.hours().year()).isEqualByComparingTo("10.00");
	}

	private static WorkloadSummary summarize(List<Entry> entries, WorkloadVariant variant, BigDecimal pensum) {
		return WorkloadCalculator.summarize(entries, variant, pensum);
	}

	private static Entry entry(Term term, String groupHours, String share, String weight, AssignmentStatus status) {
		return new Entry(term, new BigDecimal(groupHours), new BigDecimal(share), new BigDecimal(weight), status);
	}
}
