-- SF-62: overlapping validity periods are rejected by the database, not only by the services.
--
-- Periods are closed intervals [valid_from, valid_to]; valid_to NULL means open-ended, which
-- daterange(valid_from, valid_to, '[]') represents as an unbounded upper end. An exclusion
-- constraint uses a GiST index, so the check costs one index lookup per write.
-- btree_gist is needed for the equality parts (teacher_id, codes) inside a GiST index; it is a
-- trusted extension, so the database owner can create it.

CREATE EXTENSION IF NOT EXISTS btree_gist;

-- A teacher has at most one PRIMARY employment at a time (EmploymentService checks it first
-- to return a readable 409; this catches writes that bypass the service).
ALTER TABLE employments
    ADD CONSTRAINT ex_employments_primary_no_overlap
    EXCLUDE USING gist (
        teacher_id WITH =,
        daterange(valid_from, valid_to, '[]') WITH &&
    )
    WHERE (employment_type = 'PRIMARY');

-- At most one pensum rule is in force for a position, employee group and employment type on any
-- day, so PensumRuleRepository.findInForce always finds at most one rule.
ALTER TABLE pensum_rules
    ADD CONSTRAINT ex_pensum_rules_no_overlap
    EXCLUDE USING gist (
        position_id WITH =,
        employee_group WITH =,
        employment_type WITH =,
        daterange(valid_from, valid_to, '[]') WITH &&
    );
