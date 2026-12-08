-- SF-39: TEMP initial teaching load (pensum) rules valid from 2024-10-01.
--
-- TEMP values based on the statutory upper limits 
--   * RESEARCH_TEACHING: 240 h (PROFESOR: 180 h)
--   * TEACHING:          360 h (LEKTOR, INSTRUKTOR: 540 h)
--   * RESEARCH:            0 h
--
-- Combinations (position x employee_group) seeded below for PO confirmation:
--   RESEARCH_TEACHING (4): PROFESOR (180), PROFESOR_UCZELNI (240), ADIUNKT (240), ASYSTENT (240)
--   TEACHING          (8): PROFESOR (360), PROFESOR_UCZELNI (360), ADIUNKT (360), ASYSTENT (360),
--                          STARSZY_WYKLADOWCA (360), WYKLADOWCA (360), LEKTOR (540), INSTRUKTOR (540)
--   RESEARCH          (4): PROFESOR (0), PROFESOR_UCZELNI (0), ADIUNKT (0), ASYSTENT (0)
--
-- NEVER edit this migration. Close these rules and add new ones via a new
-- Flyway migration or the POST /api/v1/pensum-rules/{id}/close and POST /api/v1/pensum-rules API.

INSERT INTO pensum_rules (position_id, employee_group, employment_type, annual_hours, valid_from, valid_to)
SELECT p.id, v.employee_group, et.employment_type, v.annual_hours, DATE '2024-10-01', NULL
FROM (VALUES
    -- TEMP: RESEARCH_TEACHING
    ('PROFESOR',           'RESEARCH_TEACHING', 180.00),
    ('PROFESOR_UCZELNI',   'RESEARCH_TEACHING', 240.00),
    ('ADIUNKT',            'RESEARCH_TEACHING', 240.00),
    ('ASYSTENT',           'RESEARCH_TEACHING', 240.00),
    -- TEMP: TEACHING
    ('PROFESOR',           'TEACHING',          360.00),
    ('PROFESOR_UCZELNI',   'TEACHING',          360.00),
    ('ADIUNKT',            'TEACHING',          360.00),
    ('ASYSTENT',           'TEACHING',          360.00),
    ('STARSZY_WYKLADOWCA', 'TEACHING',          360.00),
    ('WYKLADOWCA',         'TEACHING',          360.00),
    ('LEKTOR',             'TEACHING',          540.00),
    ('INSTRUKTOR',         'TEACHING',          540.00),
    -- TEMP: RESEARCH
    ('PROFESOR',           'RESEARCH',            0.00),
    ('PROFESOR_UCZELNI',   'RESEARCH',            0.00),
    ('ADIUNKT',            'RESEARCH',            0.00),
    ('ASYSTENT',           'RESEARCH',            0.00)
) AS v(position_code, employee_group, annual_hours)
JOIN positions p ON p.code = v.position_code
CROSS JOIN (VALUES ('PRIMARY'), ('SECONDARY')) AS et(employment_type);
