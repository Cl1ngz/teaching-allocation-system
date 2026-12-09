package pl.pb.tas.teaching_allocation_system.models;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Class type (form of classes) from the dictionary.
 *
 * @param id         identifier
 * @param code       stable code (e.g. LECTURE)
 * @param name       display name
 * @param hourWeight weight of one hour of this class type in the workload
 */
@Schema(description = "Class type dictionary entry.")
public record ClassTypeResponse(
        @Schema(example = "1") Long id,
        @Schema(example = "LECTURE") String code,
        @Schema(example = "wykład") String name,
        @Schema(description = "Weight of one teaching hour of this class type.", example = "1.00") BigDecimal hourWeight) {
}
