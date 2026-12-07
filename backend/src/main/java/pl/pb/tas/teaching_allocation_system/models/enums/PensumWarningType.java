package pl.pb.tas.teaching_allocation_system.models.enums;

/** Situations in which the pensum is still calculated, but the user should be told (SF-40). */
public enum PensumWarningType {
	/** No pensum rule for an employment; the employment was skipped. */
	NO_PENSUM_RULE,
	/** Reductions are larger than the base pensum; they were cut down to the base. */
	REDUCTION_EXCEEDS_BASE,
	/** Active teacher without any employment in the academic year; no snapshot was written. */
	NO_EMPLOYMENT
}
