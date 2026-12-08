package pl.pb.tas.teaching_allocation_system.services;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import pl.pb.tas.teaching_allocation_system.models.PensumEmploymentItem;
import pl.pb.tas.teaching_allocation_system.models.entities.AcademicDegree;
import pl.pb.tas.teaching_allocation_system.models.entities.Employment;
import pl.pb.tas.teaching_allocation_system.models.entities.OrganizationalUnit;
import pl.pb.tas.teaching_allocation_system.models.entities.PensumRule;
import pl.pb.tas.teaching_allocation_system.models.entities.Position;
import pl.pb.tas.teaching_allocation_system.models.entities.Teacher;
import pl.pb.tas.teaching_allocation_system.models.enums.EmployeeGroup;
import pl.pb.tas.teaching_allocation_system.models.enums.EmploymentType;
import pl.pb.tas.teaching_allocation_system.models.enums.PensumWarningType;
import pl.pb.tas.teaching_allocation_system.models.enums.UnitType;
import pl.pb.tas.teaching_allocation_system.services.PensumCalculator.EmploymentRule;
import pl.pb.tas.teaching_allocation_system.services.PensumCalculator.Result;

import static org.assertj.core.api.Assertions.assertThat;

/** Pensum arithmetic of SF-40 on the 365-day academic year 2026/2027. */
class PensumCalculatorTest {

	private static final LocalDate YEAR_START = LocalDate.of(2026, 10, 1);
	private static final LocalDate YEAR_END = LocalDate.of(2027, 9, 30);
	private static final Long TEACHER_ID = 7L;

	private static final Teacher TEACHER = new Teacher(new AcademicDegree("DR", "doktor", 20), "Jan", "Kowalski", "jan@pb.edu.pl");
	private static final OrganizationalUnit UNIT = new OrganizationalUnit(UnitType.DEPARTMENT, "Katedra", null);
	private static final Position ASSISTANT = new Position("ASYSTENT", "asystent");
	private static final Position ADJUNCT = new Position("ADIUNKT", "adiunkt");

	@Test
	@DisplayName("Full time (fte 1.0) for the whole year gives exactly annual_hours")
	void fullTimeWholeYear() {
		Employment employment = employment(1L, ADJUNCT, EmploymentType.PRIMARY, "1.00", LocalDate.of(2020, 10, 1), null);

		Result result = calculate(List.of(withRule(employment, "240.00")), "0");

		assertThat(result.baseHours()).isEqualByComparingTo("240.00");
		assertThat(result.reductionHours()).isEqualByComparingTo("0.00");
		assertThat(result.warnings()).isEmpty();
		PensumEmploymentItem item = result.employments().getFirst();
		assertThat(item.periodShare()).isEqualByComparingTo("1.0000");
		assertThat(item.countedFrom()).isEqualTo(YEAR_START);
		assertThat(item.countedTo()).isEqualTo(YEAR_END);
	}

	@Test
	@DisplayName("Half time (fte 0.5) gives half of the rule hours")
	void halfTime() {
		Employment employment = employment(1L, ADJUNCT, EmploymentType.PRIMARY, "0.50", LocalDate.of(2020, 10, 1), null);

		Result result = calculate(List.of(withRule(employment, "240.00")), "0");

		assertThat(result.baseHours()).isEqualByComparingTo("120.00");
	}

	@Test
	@DisplayName("Change of position during the year: each position counted for its own days, no double counting")
	void positionChangeIsProportionalToDays() {
		// 2026-10-01 .. 2027-03-31 = 182 days as assistant, 2027-04-01 .. 2027-09-30 = 183 days as adjunct.
		Employment before = employment(1L, ASSISTANT, EmploymentType.PRIMARY, "1.00",
				LocalDate.of(2020, 10, 1), LocalDate.of(2027, 3, 31));
		Employment after = employment(2L, ADJUNCT, EmploymentType.PRIMARY, "1.00", LocalDate.of(2027, 4, 1), null);

		Result result = calculate(List.of(withRule(before, "240.00"), withRule(after, "360.00")), "0");

		// 240 x 182/365 + 360 x 183/365 = 300.1643..., rounded once at the end.
		assertThat(result.baseHours()).isEqualByComparingTo("300.16");
		assertThat(result.employments()).extracting(PensumEmploymentItem::periodShare)
				.usingElementComparator(BigDecimal::compareTo)
				.containsExactly(new BigDecimal("0.4986"), new BigDecimal("0.5014"));
		assertThat(result.employments().get(0).countedTo()).isEqualTo(LocalDate.of(2027, 3, 31));
		assertThat(result.employments().get(1).countedFrom()).isEqualTo(LocalDate.of(2027, 4, 1));
	}

	@Test
	@DisplayName("Primary and secondary employments add up, each with its own rule")
	void primaryAndSecondaryAddUp() {
		Employment primary = employment(1L, ADJUNCT, EmploymentType.PRIMARY, "1.00", LocalDate.of(2020, 10, 1), null);
		Employment secondary = employment(2L, ADJUNCT, EmploymentType.SECONDARY, "0.50", LocalDate.of(2025, 10, 1), null);

		Result result = calculate(List.of(withRule(primary, "240.00"), withRule(secondary, "360.00")), "0");

		assertThat(result.baseHours()).isEqualByComparingTo("420.00");
		assertThat(result.employments()).extracting(PensumEmploymentItem::hours)
				.usingElementComparator(BigDecimal::compareTo)
				.containsExactly(new BigDecimal("240.00"), new BigDecimal("180.00"));
	}

	@Test
	@DisplayName("Employment without a rule is skipped with a warning; the rest is still counted")
	void missingRuleSkipsEmploymentWithWarning() {
		Employment withRule = employment(1L, ADJUNCT, EmploymentType.PRIMARY, "1.00", LocalDate.of(2020, 10, 1), null);
		Employment withoutRule = employment(2L, ASSISTANT, EmploymentType.SECONDARY, "0.50", LocalDate.of(2025, 10, 1), null);

		Result result = calculate(List.of(withRule(withRule, "240.00"),
				new EmploymentRule(withoutRule, null, YEAR_START)), "0");

		assertThat(result.baseHours()).isEqualByComparingTo("240.00");
		assertThat(result.warnings()).singleElement().satisfies(warning -> {
			assertThat(warning.type()).isEqualTo(PensumWarningType.NO_PENSUM_RULE);
			assertThat(warning.employmentId()).isEqualTo(2L);
			assertThat(warning.teacherId()).isEqualTo(TEACHER_ID);
		});
		assertThat(result.employments().get(1).hours()).isNull();
		assertThat(result.employments().get(1).ruleAnnualHours()).isNull();
	}

	@Test
	@DisplayName("Reductions are subtracted as they are when smaller than the base")
	void reductionsWithinBase() {
		Employment employment = employment(1L, ADJUNCT, EmploymentType.PRIMARY, "1.00", LocalDate.of(2020, 10, 1), null);

		Result result = calculate(List.of(withRule(employment, "240.00")), "30");

		assertThat(result.reductionHours()).isEqualByComparingTo("30.00");
		assertThat(result.warnings()).isEmpty();
	}

	@Test
	@DisplayName("Reductions larger than the base are cut down to the base with a warning")
	void reductionsAboveBaseAreCut() {
		Employment employment = employment(1L, ADJUNCT, EmploymentType.PRIMARY, "0.50", LocalDate.of(2020, 10, 1), null);

		Result result = calculate(List.of(withRule(employment, "240.00")), "150");

		assertThat(result.baseHours()).isEqualByComparingTo("120.00");
		assertThat(result.reductionHours()).isEqualByComparingTo("120.00");
		assertThat(result.warnings()).singleElement()
				.extracting("type").isEqualTo(PensumWarningType.REDUCTION_EXCEEDS_BASE);
	}

	@Test
	@DisplayName("Rule date is the later of the year start and the employment start")
	void ruleDateIsLaterOfYearStartAndEmploymentStart() {
		Employment old = employment(1L, ADJUNCT, EmploymentType.PRIMARY, "1.00", LocalDate.of(2020, 10, 1), null);
		Employment fresh = employment(2L, ADJUNCT, EmploymentType.PRIMARY, "1.00", LocalDate.of(2027, 2, 15), null);

		assertThat(PensumCalculator.ruleDate(YEAR_START, old)).isEqualTo(YEAR_START);
		assertThat(PensumCalculator.ruleDate(YEAR_START, fresh)).isEqualTo(LocalDate.of(2027, 2, 15));
	}

	@Test
	@DisplayName("Employment ended before the year adds nothing")
	void employmentOutsideYearIsIgnored() {
		Employment ended = employment(1L, ADJUNCT, EmploymentType.PRIMARY, "1.00",
				LocalDate.of(2015, 10, 1), LocalDate.of(2026, 9, 30));

		Result result = calculate(List.of(withRule(ended, "240.00")), "0");

		assertThat(result.baseHours()).isEqualByComparingTo("0.00");
		assertThat(result.employments()).isEmpty();
	}

	private static Result calculate(List<EmploymentRule> employments, String reductions) {
		return PensumCalculator.calculate(TEACHER_ID, YEAR_START, YEAR_END, employments, new BigDecimal(reductions));
	}

	private static EmploymentRule withRule(Employment employment, String annualHours) {
		PensumRule rule = new PensumRule(employment.getPosition(), employment.getEmployeeGroup(),
				employment.getEmploymentType(), new BigDecimal(annualHours), LocalDate.of(2024, 10, 1), null);
		return new EmploymentRule(employment, rule, PensumCalculator.ruleDate(YEAR_START, employment));
	}

	private static Employment employment(Long id, Position position, EmploymentType type, String fte,
			LocalDate validFrom, LocalDate validTo) {
		Employment employment = new Employment(TEACHER, UNIT, position, EmployeeGroup.RESEARCH_TEACHING, type,
				new BigDecimal(fte), validFrom, validTo);
		ReflectionTestUtils.setField(employment, "id", id);
		return employment;
	}
}
