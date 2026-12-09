package pl.pb.tas.teaching_allocation_system.models.enums;

/** Workload compared with the effective pensum (SF-44); calculated on the fly, never stored. */
public enum WorkloadStatus {
	/** Weighted hours below the pensum by more than 0.01 h. */
	UNDER,
	/** Weighted hours within 0.01 h of the pensum. */
	MET,
	/** Weighted hours above the pensum by more than 0.01 h. */
	OVER,
	/** No pensum snapshot for the teacher and year (SF-40 not run yet). */
	NO_PENSUM
}
