package pl.pb.tas.teaching_allocation_system.models.enums;

/** Which assignments count in a workload (SF-44). CANCELLED never counts. */
public enum WorkloadVariant {
	/** APPROVED assignments only. */
	APPROVED,
	/** DRAFT and APPROVED assignments. */
	PLANNED
}
