package pl.pb.tas.teaching_allocation_system.validation;

import java.time.LocalDate;

/** A request object with a start and an end date; see {@link EndAfterStart}. */
public interface DatePeriod {

    LocalDate startDate();

    LocalDate endDate();
}
