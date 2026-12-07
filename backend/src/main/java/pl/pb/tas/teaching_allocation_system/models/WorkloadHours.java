package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

/** Hours of a workload per semester and for the whole academic year (SF-44). */
@Schema(description = "Hours in the winter and summer semester and in the whole academic year.")
public record WorkloadHours(
		@Schema(example = "120.00") BigDecimal winter,
		@Schema(example = "105.00") BigDecimal summer,
		@Schema(example = "225.00") BigDecimal year) {
}
