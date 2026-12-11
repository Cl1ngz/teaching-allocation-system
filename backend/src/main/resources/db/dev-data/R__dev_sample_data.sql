-- SF-16, SF-45: sample data for local development ("dev" profile only).
--
-- All people are fictional; e-mails use the reserved .example domain.
-- Every sample unit, teacher, course and class group has usos_id starting with
-- "DEV-" (and sample duty types use code starting with "DEV-"), which is how
-- the cleanup script (backend/docs/dev-sample-data-cleanup.sql) finds them.
--
-- This is a Flyway repeatable migration: it runs after the versioned ones and
-- again only when this file changes. Every insert skips rows that already
-- exist, so a re-run never duplicates data.
--
-- Edge cases for the teacher list (SF-16):
--   DEV-T10  two current employments (PRIMARY + SECONDARY in another unit)
--   DEV-T11  position change: ended ASYSTENT employment, current ADIUNKT one
--   DEV-T12  no active employment (the only one ended)
--   DEV-T13  inactive teacher (active = false)
--   DEV-T14  only a SECONDARY, part-time employment (FTE 0.25 -> 135 h pensum)
--   DEV-T15  no employment at all
--   DEV-T03 / DEV-T04  same position (ADIUNKT) in different staff groups
--
-- Edge cases for planning, assignments and workload in 2026/2027 (SF-45):
--   Workload statuses (against V10 TEMP pensum rules, class weights 1.00):
--     DEV-T01  MET   with pensum reduction: base 180 h - 60 h duty (DEV-KIEROWNIK)
--                    = 120 h effective; assigned 120 h APPROVED (120 h PLANNED)
--     DEV-T02  MET   without reduction: base 240 h; assigned 240 h APPROVED (240 h PLANNED)
--     DEV-T03  OVER  base 240 h; assigned 270 h APPROVED (285 h PLANNED with 15 h DRAFT)
--     DEV-T04  UNDER base 360 h; assigned 90 h APPROVED (90 h PLANNED)
--     DEV-T05  UNDER base 240 h; assigned 75 h APPROVED (105 h PLANNED with 30 h DRAFT)
--     DEV-T06  UNDER base 360 h; assigned 30 h APPROVED (60 h PLANNED with 30 h DRAFT)
--     DEV-T07  UNDER base 360 h; assigned 60 h APPROVED (90 h PLANNED with 30 h DRAFT)
--     DEV-T11  UNDER base 240 h (current ADIUNKT only); assigned 45 h APPROVED
--     DEV-T14  UNDER base 135 h (540 * 0.25 FTE); assigned 60 h APPROVED
--   Group & assignment edge cases:
--     DEV-G12  50/50 split group (DEV-C3 PROJECT P3: DEV-T02 50% + DEV-T05 50%, APPROVED)
--     DEV-G04, DEV-G24, DEV-G28  unassigned groups (winter WI, winter WE, summer WI)
--     DEV-G20, DEV-G27, DEV-G35, DEV-G38  DRAFT assignments (remaining assigned are APPROVED)
--   Course degree requirements:
--     DEV-C4, DEV-C7, DEV-C10  require minimum academic degree DR
--   Duty reduction (teacher_duties):
--     DEV-T01  60 h reduction (DEV-KIEROWNIK, ADMINISTRATIVE) in 2026/2027

-- Units: faculties, then departments, then divisions, so each level can find
-- its parent by usos_id.
INSERT INTO organizational_units (unit_type, name, short_name, usos_id, parent_id)
VALUES
    ('FACULTY', 'Wydział Informatyki', 'WI', 'DEV-W1', NULL),
    ('FACULTY', 'Wydział Elektryczny', 'WE', 'DEV-W2', NULL)
ON CONFLICT (usos_id) DO NOTHING;

INSERT INTO organizational_units (unit_type, name, short_name, usos_id, parent_id)
SELECT 'DEPARTMENT', v.name, v.short_name, v.usos_id, p.id
FROM (VALUES
    ('Katedra Oprogramowania',           'KO',  'DEV-K11', 'DEV-W1'),
    ('Katedra Systemów Informatycznych', 'KSI', 'DEV-K12', 'DEV-W1'),
    ('Katedra Automatyki',               'KA',  'DEV-K21', 'DEV-W2')
) AS v (name, short_name, usos_id, parent_usos_id)
JOIN organizational_units p ON p.usos_id = v.parent_usos_id
ON CONFLICT (usos_id) DO NOTHING;

INSERT INTO organizational_units (unit_type, name, short_name, usos_id, parent_id)
SELECT 'DIVISION', v.name, v.short_name, v.usos_id, p.id
FROM (VALUES
    ('Zakład Inżynierii Oprogramowania', 'ZIO', 'DEV-Z111', 'DEV-K11'),
    ('Zakład Baz Danych',                'ZBD', 'DEV-Z112', 'DEV-K11')
) AS v (name, short_name, usos_id, parent_usos_id)
JOIN organizational_units p ON p.usos_id = v.parent_usos_id
ON CONFLICT (usos_id) DO NOTHING;

-- Teachers (fictional).
INSERT INTO teachers (academic_degree_id, first_name, last_name, email, usos_id, active)
SELECT d.id, v.first_name, v.last_name, v.email, v.usos_id, v.active
FROM (VALUES
    ('PROF',   'Anna',       'Przykładowa',     'anna.przykladowa@tas.example',       'DEV-T01', true),
    ('DR_HAB', 'Jan',        'Testowy',         'jan.testowy@tas.example',            'DEV-T02', true),
    ('DR',     'Katarzyna',  'Wzorcowa',        'katarzyna.wzorcowa@tas.example',     'DEV-T03', true),
    ('DR',     'Piotr',      'Próbny',          'piotr.probny@tas.example',           'DEV-T04', true),
    ('MGR',    'Magdalena',  'Modelowa',        'magdalena.modelowa@tas.example',     'DEV-T05', true),
    ('MGR',    'Tomasz',     'Roboczy',         'tomasz.roboczy@tas.example',         'DEV-T06', true),
    ('DR',     'Ewa',        'Demonstracyjna',  'ewa.demonstracyjna@tas.example',     'DEV-T07', true),
    ('MGR',    'Michał',     'Szkicowy',        'michal.szkicowy@tas.example',        'DEV-T08', true),
    ('DR',     'Joanna',     'Fikcyjna',        'joanna.fikcyjna@tas.example',        'DEV-T09', true),
    ('DR_HAB', 'Paweł',      'Umowny',          'pawel.umowny@tas.example',           'DEV-T10', true),
    ('DR',     'Agnieszka',  'Pomocnicza',      'agnieszka.pomocnicza@tas.example',   'DEV-T11', true),
    ('MGR',    'Krzysztof',  'Zastępczy',       'krzysztof.zastepczy@tas.example',    'DEV-T12', true),
    ('DR',     'Barbara',    'Makietowa',       'barbara.makietowa@tas.example',      'DEV-T13', false),
    ('MGR',    'Marek',      'Ćwiczebny',       'marek.cwiczebny@tas.example',        'DEV-T14', true),
    ('MGR',    'Zofia',      'Szkoleniowa',     'zofia.szkoleniowa@tas.example',      'DEV-T15', true)
) AS v (degree_code, first_name, last_name, email, usos_id, active)
JOIN academic_degrees d ON d.code = v.degree_code
ON CONFLICT (usos_id) DO NOTHING;

-- Employments. They have no natural unique key, so a row is skipped when the
-- same teacher already has the same position in the same unit from the same date.
INSERT INTO employments (teacher_id, unit_id, position_id, employee_group, employment_type, fte, valid_from, valid_to)
SELECT t.id, u.id, p.id, v.employee_group, v.employment_type, v.fte, v.valid_from, v.valid_to
FROM (VALUES
    ('DEV-T01', 'DEV-K11',  'PROFESOR',           'RESEARCH_TEACHING', 'PRIMARY',   1.00::numeric(3,2), DATE '2015-10-01', NULL::date),
    ('DEV-T02', 'DEV-Z111', 'PROFESOR_UCZELNI',   'RESEARCH_TEACHING', 'PRIMARY',   1.00, DATE '2018-10-01', NULL),
    ('DEV-T03', 'DEV-Z112', 'ADIUNKT',            'RESEARCH_TEACHING', 'PRIMARY',   1.00, DATE '2019-10-01', NULL),
    ('DEV-T04', 'DEV-Z112', 'ADIUNKT',            'TEACHING',          'PRIMARY',   1.00, DATE '2021-10-01', NULL),
    ('DEV-T05', 'DEV-K12',  'ASYSTENT',           'RESEARCH_TEACHING', 'PRIMARY',   1.00, DATE '2023-10-01', NULL),
    ('DEV-T06', 'DEV-K12',  'WYKLADOWCA',         'TEACHING',          'PRIMARY',   1.00, DATE '2020-10-01', NULL),
    ('DEV-T07', 'DEV-K21',  'STARSZY_WYKLADOWCA', 'TEACHING',          'PRIMARY',   1.00, DATE '2017-10-01', NULL),
    ('DEV-T08', 'DEV-K21',  'LEKTOR',             'TEACHING',          'PRIMARY',   1.00, DATE '2022-10-01', NULL),
    ('DEV-T09', 'DEV-Z111', 'ADIUNKT',            'RESEARCH',          'PRIMARY',   1.00, DATE '2024-10-01', NULL),
    ('DEV-T10', 'DEV-K11',  'PROFESOR_UCZELNI',   'RESEARCH_TEACHING', 'PRIMARY',   1.00, DATE '2016-10-01', NULL),
    ('DEV-T10', 'DEV-K21',  'ADIUNKT',            'TEACHING',          'SECONDARY', 0.50, DATE '2025-10-01', NULL),
    ('DEV-T11', 'DEV-K12',  'ASYSTENT',           'RESEARCH_TEACHING', 'PRIMARY',   1.00, DATE '2016-10-01', DATE '2020-09-30'),
    ('DEV-T11', 'DEV-K12',  'ADIUNKT',            'RESEARCH_TEACHING', 'PRIMARY',   1.00, DATE '2020-10-01', NULL),
    ('DEV-T12', 'DEV-K12',  'ASYSTENT',           'RESEARCH_TEACHING', 'PRIMARY',   1.00, DATE '2021-10-01', DATE '2025-09-30'),
    ('DEV-T13', 'DEV-Z111', 'ADIUNKT',            'RESEARCH_TEACHING', 'PRIMARY',   1.00, DATE '2018-10-01', DATE '2024-09-30'),
    ('DEV-T14', 'DEV-K21',  'INSTRUKTOR',         'TEACHING',          'SECONDARY', 0.25, DATE '2025-10-01', NULL)
) AS v (teacher_usos_id, unit_usos_id, position_code, employee_group, employment_type, fte, valid_from, valid_to)
JOIN teachers t             ON t.usos_id = v.teacher_usos_id
JOIN organizational_units u ON u.usos_id = v.unit_usos_id
JOIN positions p            ON p.code = v.position_code
WHERE NOT EXISTS (
    SELECT 1
    FROM employments e
    WHERE e.teacher_id = t.id
      AND e.unit_id = u.id
      AND e.position_id = p.id
      AND e.valid_from = v.valid_from
);

-- ---------------------------------------------------------------------------
-- Academic calendar: 2026/2027 with WINTER and SUMMER semesters
-- ---------------------------------------------------------------------------
INSERT INTO academic_years (label, start_date, end_date)
VALUES ('2026/2027', DATE '2026-10-01', DATE '2027-09-30')
ON CONFLICT (label) DO NOTHING;

INSERT INTO semesters (academic_year_id, term, start_date, end_date)
SELECT y.id, v.term, v.start_date, v.end_date
FROM (VALUES
    ('WINTER', DATE '2026-10-01', DATE '2027-02-14'),
    ('SUMMER', DATE '2027-02-15', DATE '2027-09-30')
) AS v (term, start_date, end_date)
JOIN academic_years y ON y.label = '2026/2027'
ON CONFLICT (academic_year_id, term) DO NOTHING;

-- ---------------------------------------------------------------------------
-- Duty types and pensum reductions (teacher_duties)
-- ---------------------------------------------------------------------------
INSERT INTO duty_types (code, name, category, default_reduction_hours)
VALUES
    ('DEV-KIEROWNIK', 'Kierownik katedry',            'ADMINISTRATIVE',   60.00::numeric(6,2)),
    ('DEV-GRANT',     'Kierownik projektu badawczego', 'RESEARCH_PROJECT', 30.00)
ON CONFLICT (code) DO NOTHING;

INSERT INTO teacher_duties (teacher_id, academic_year_id, duty_type_id, reduction_hours, note)
SELECT t.id, y.id, dt.id, v.reduction_hours, v.note
FROM (VALUES
    ('DEV-T01', '2026/2027', 'DEV-KIEROWNIK', 60.00::numeric(6,2), 'Obniżka pensum z tytułu pełnienia funkcji kierownika katedry')
) AS v (teacher_usos_id, year_label, duty_code, reduction_hours, note)
JOIN teachers t         ON t.usos_id = v.teacher_usos_id
JOIN academic_years y   ON y.label = v.year_label
JOIN duty_types dt      ON dt.code = v.duty_code
WHERE NOT EXISTS (
    SELECT 1
    FROM teacher_duties td
    WHERE td.teacher_id = t.id
      AND td.academic_year_id = y.id
      AND td.duty_type_id = dt.id
);

-- ---------------------------------------------------------------------------
-- Course catalogue (10 courses across all departments and divisions)
-- ---------------------------------------------------------------------------
INSERT INTO courses (unit_id, min_degree_id, code, name, name_en, ects, usos_id)
SELECT u.id, d.id, v.code, v.name, v.name_en, v.ects, v.usos_id
FROM (VALUES
    ('DEV-K11',  NULL,  'DEV-BD',   'Bazy danych',                  'Databases',                        6.0::numeric(4,1), 'DEV-C1'),
    ('DEV-K11',  NULL,  'DEV-ALGO', 'Algorytmy i struktury danych', 'Algorithms and Data Structures',   5.0,               'DEV-C2'),
    ('DEV-Z111', NULL,  'DEV-IO',   'Inżynieria oprogramowania',    'Software Engineering',             6.0,               'DEV-C3'),
    ('DEV-Z112', 'DR',  'DEV-ABD',  'Zaawansowane bazy danych',     'Advanced Databases',               5.0,               'DEV-C4'),
    ('DEV-K12',  NULL,  'DEV-SO',   'Systemy operacyjne',           'Operating Systems',                5.0,               'DEV-C5'),
    ('DEV-K12',  NULL,  'DEV-SK',   'Sieci komputerowe',            'Computer Networks',                5.0,               'DEV-C6'),
    ('DEV-K11',  'DR',  'DEV-SI',   'Sztuczna inteligencja',        'Artificial Intelligence',          6.0,               'DEV-C7'),
    ('DEV-K21',  NULL,  'DEV-PA',   'Podstawy automatyki',          'Fundamentals of Automation',       5.0,               'DEV-C8'),
    ('DEV-K21',  NULL,  'DEV-PLC',  'Sterowniki programowalne PLC', 'Programmable Logic Controllers',   4.0,               'DEV-C9'),
    ('DEV-Z111', 'DR',  'DEV-SEM',  'Seminarium dyplomowe',         'Diploma Seminar',                  3.0,               'DEV-C10')
) AS v (unit_usos_id, min_degree_code, code, name, name_en, ects, usos_id)
JOIN organizational_units u ON u.usos_id = v.unit_usos_id
LEFT JOIN academic_degrees d ON d.code = v.min_degree_code
ON CONFLICT (usos_id) DO UPDATE
    SET name_en = COALESCE(courses.name_en, EXCLUDED.name_en);

INSERT INTO course_class_hours (course_id, class_type_id, hours)
SELECT c.id, t.id, v.hours
FROM (VALUES
    ('DEV-C1',  'LECTURE',  15.00::numeric(6,2)),
    ('DEV-C1',  'LAB',      30.00),
    ('DEV-C2',  'LECTURE',  30.00),
    ('DEV-C2',  'TUTORIAL', 30.00),
    ('DEV-C3',  'LECTURE',  30.00),
    ('DEV-C3',  'PROJECT',  30.00),
    ('DEV-C4',  'LECTURE',  30.00),
    ('DEV-C4',  'LAB',      30.00),
    ('DEV-C5',  'LECTURE',  30.00),
    ('DEV-C5',  'LAB',      30.00),
    ('DEV-C6',  'LECTURE',  15.00),
    ('DEV-C6',  'LAB',      30.00),
    ('DEV-C7',  'LECTURE',  30.00),
    ('DEV-C7',  'LAB',      30.00),
    ('DEV-C7',  'SEMINAR',  15.00),
    ('DEV-C8',  'LECTURE',  30.00),
    ('DEV-C8',  'TUTORIAL', 15.00),
    ('DEV-C8',  'LAB',      30.00),
    ('DEV-C9',  'LECTURE',  15.00),
    ('DEV-C9',  'LAB',      30.00),
    ('DEV-C10', 'SEMINAR',  30.00)
) AS v (course_usos_id, type_code, hours)
JOIN courses c ON c.usos_id = v.course_usos_id
JOIN class_types t ON t.code = v.type_code
ON CONFLICT (course_id, class_type_id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- Course offerings in WINTER and SUMMER semesters of 2026/2027.
-- DEV-C1, DEV-C2, DEV-C6 and DEV-C9 stay PLANNED so more groups can be added
-- through the API in local development; the rest are OPEN.
-- ---------------------------------------------------------------------------
INSERT INTO course_offerings (course_id, semester_id, status)
SELECT c.id, s.id, v.status
FROM (VALUES
    ('DEV-C1',  'WINTER', 'PLANNED'),
    ('DEV-C2',  'WINTER', 'PLANNED'),
    ('DEV-C3',  'WINTER', 'OPEN'),
    ('DEV-C4',  'WINTER', 'OPEN'),
    ('DEV-C5',  'WINTER', 'OPEN'),
    ('DEV-C8',  'WINTER', 'OPEN'),
    ('DEV-C6',  'SUMMER', 'PLANNED'),
    ('DEV-C7',  'SUMMER', 'OPEN'),
    ('DEV-C9',  'SUMMER', 'PLANNED'),
    ('DEV-C10', 'SUMMER', 'OPEN')
) AS v (course_usos_id, term, status)
JOIN courses c ON c.usos_id = v.course_usos_id
JOIN academic_years y ON y.label = '2026/2027'
JOIN semesters s ON s.academic_year_id = y.id AND s.term = v.term
ON CONFLICT (course_id, semester_id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- Class groups (43 groups across WINTER and SUMMER, all with DEV- usos_id).
-- ON CONFLICT backfills usos_id on the 4 groups created earlier by SF-42.
-- ---------------------------------------------------------------------------
INSERT INTO class_groups (offering_id, class_type_id, group_code, hours, student_count, usos_id)
SELECT o.id, t.id, v.group_code, v.hours, v.student_count, v.group_usos_id
FROM (VALUES
    -- WINTER: DEV-C1 (Bazy danych)
    ('DEV-C1',  'WINTER', 'LECTURE',  'W1', 15.00::numeric(6,2), NULL::int, 'DEV-G01'),
    ('DEV-C1',  'WINTER', 'LAB',      'L1', 30.00,               20,        'DEV-G02'),
    ('DEV-C1',  'WINTER', 'LAB',      'L2', 30.00,               20,        'DEV-G03'),
    ('DEV-C1',  'WINTER', 'LAB',      'L3', 30.00,               18,        'DEV-G04'),
    -- WINTER: DEV-C2 (Algorytmy i struktury danych)
    ('DEV-C2',  'WINTER', 'LECTURE',  'W1', 30.00,               90,        'DEV-G05'),
    ('DEV-C2',  'WINTER', 'TUTORIAL', 'T1', 30.00,               25,        'DEV-G06'),
    ('DEV-C2',  'WINTER', 'TUTORIAL', 'T2', 30.00,               25,        'DEV-G07'),
    ('DEV-C2',  'WINTER', 'TUTORIAL', 'T3', 30.00,               24,        'DEV-G08'),
    -- WINTER: DEV-C3 (Inżynieria oprogramowania)
    ('DEV-C3',  'WINTER', 'LECTURE',  'W1', 30.00,               80,        'DEV-G09'),
    ('DEV-C3',  'WINTER', 'PROJECT',  'P1', 30.00,               16,        'DEV-G10'),
    ('DEV-C3',  'WINTER', 'PROJECT',  'P2', 30.00,               16,        'DEV-G11'),
    ('DEV-C3',  'WINTER', 'PROJECT',  'P3', 30.00,               15,        'DEV-G12'),
    -- WINTER: DEV-C4 (Zaawansowane bazy danych, min_degree = DR)
    ('DEV-C4',  'WINTER', 'LECTURE',  'W1', 30.00,               60,        'DEV-G13'),
    ('DEV-C4',  'WINTER', 'LAB',      'L1', 30.00,               18,        'DEV-G14'),
    ('DEV-C4',  'WINTER', 'LAB',      'L2', 30.00,               18,        'DEV-G15'),
    ('DEV-C4',  'WINTER', 'LAB',      'L3', 30.00,               16,        'DEV-G16'),
    -- WINTER: DEV-C5 (Systemy operacyjne)
    ('DEV-C5',  'WINTER', 'LECTURE',  'W1', 30.00,               85,        'DEV-G17'),
    ('DEV-C5',  'WINTER', 'LAB',      'L1', 30.00,               20,        'DEV-G18'),
    ('DEV-C5',  'WINTER', 'LAB',      'L2', 30.00,               20,        'DEV-G19'),
    ('DEV-C5',  'WINTER', 'LAB',      'L3', 30.00,               20,        'DEV-G20'),
    -- WINTER: DEV-C8 (Podstawy automatyki, WE)
    ('DEV-C8',  'WINTER', 'LECTURE',  'W1', 30.00,               70,        'DEV-G21'),
    ('DEV-C8',  'WINTER', 'TUTORIAL', 'T1', 15.00,               25,        'DEV-G22'),
    ('DEV-C8',  'WINTER', 'LAB',      'L1', 30.00,               15,        'DEV-G23'),
    ('DEV-C8',  'WINTER', 'LAB',      'L2', 30.00,               15,        'DEV-G24'),
    -- SUMMER: DEV-C6 (Sieci komputerowe)
    ('DEV-C6',  'SUMMER', 'LECTURE',  'W1', 15.00,               75,        'DEV-G25'),
    ('DEV-C6',  'SUMMER', 'LAB',      'L1', 30.00,               20,        'DEV-G26'),
    ('DEV-C6',  'SUMMER', 'LAB',      'L2', 30.00,               20,        'DEV-G27'),
    ('DEV-C6',  'SUMMER', 'LAB',      'L3', 30.00,               18,        'DEV-G28'),
    -- SUMMER: DEV-C7 (Sztuczna inteligencja, min_degree = DR)
    ('DEV-C7',  'SUMMER', 'LECTURE',  'W1', 30.00,               70,        'DEV-G29'),
    ('DEV-C7',  'SUMMER', 'SEMINAR',  'S1', 15.00,               20,        'DEV-G30'),
    ('DEV-C7',  'SUMMER', 'LAB',      'L1', 30.00,               18,        'DEV-G31'),
    ('DEV-C7',  'SUMMER', 'LAB',      'L2', 30.00,               18,        'DEV-G32'),
    ('DEV-C7',  'SUMMER', 'LAB',      'L3', 30.00,               18,        'DEV-G33'),
    ('DEV-C7',  'SUMMER', 'LAB',      'L4', 30.00,               16,        'DEV-G34'),
    ('DEV-C7',  'SUMMER', 'SEMINAR',  'S2', 15.00,               18,        'DEV-G35'),
    ('DEV-C7',  'SUMMER', 'SEMINAR',  'S3', 15.00,               18,        'DEV-G36'),
    -- SUMMER: DEV-C9 (Sterowniki programowalne PLC, WE)
    ('DEV-C9',  'SUMMER', 'LECTURE',  'W1', 15.00,               50,        'DEV-G37'),
    ('DEV-C9',  'SUMMER', 'LAB',      'L1', 30.00,               15,        'DEV-G38'),
    ('DEV-C9',  'SUMMER', 'LAB',      'L2', 30.00,               15,        'DEV-G39'),
    -- SUMMER: DEV-C10 (Seminarium dyplomowe, min_degree = DR)
    ('DEV-C10', 'SUMMER', 'SEMINAR',  'S1', 30.00,               12,        'DEV-G40'),
    ('DEV-C10', 'SUMMER', 'SEMINAR',  'S2', 30.00,               12,        'DEV-G41'),
    ('DEV-C10', 'SUMMER', 'SEMINAR',  'S3', 30.00,               12,        'DEV-G42'),
    ('DEV-C10', 'SUMMER', 'SEMINAR',  'S4', 30.00,               12,        'DEV-G43')
) AS v (course_usos_id, term, type_code, group_code, hours, student_count, group_usos_id)
JOIN courses c          ON c.usos_id = v.course_usos_id
JOIN class_types t      ON t.code = v.type_code
JOIN academic_years y   ON y.label = '2026/2027'
JOIN semesters s        ON s.academic_year_id = y.id AND s.term = v.term
JOIN course_offerings o ON o.course_id = c.id AND o.semester_id = s.id
ON CONFLICT (offering_id, class_type_id, group_code) DO UPDATE
    SET usos_id = COALESCE(class_groups.usos_id, EXCLUDED.usos_id);

-- ---------------------------------------------------------------------------
-- Teaching assignments (DRAFT + APPROVED, 50/50 split on DEV-G12;
-- DEV-G04, DEV-G24 and DEV-G28 intentionally stay unassigned).
-- ---------------------------------------------------------------------------
INSERT INTO teaching_assignments (class_group_id, teacher_id, share_percent, status)
SELECT g.id, t.id, v.share_percent, v.status
FROM (VALUES
    -- DEV-T01 (PROF, base 180 h - 60 h duty = 120 h effective -> 120 h APPROVED = MET)
    ('DEV-G01', 'DEV-T01', 100.00::numeric(5,2), 'APPROVED'),
    ('DEV-G05', 'DEV-T01', 100.00,               'APPROVED'),
    ('DEV-G13', 'DEV-T01', 100.00,               'APPROVED'),
    ('DEV-G29', 'DEV-T01', 100.00,               'APPROVED'),
    ('DEV-G30', 'DEV-T01', 100.00,               'APPROVED'),

    -- DEV-T02 (DR_HAB, base 240 h -> 240 h APPROVED = MET; includes 50% of DEV-G12)
    ('DEV-G09', 'DEV-T02', 100.00,               'APPROVED'),
    ('DEV-G10', 'DEV-T02', 100.00,               'APPROVED'),
    ('DEV-G11', 'DEV-T02', 100.00,               'APPROVED'),
    ('DEV-G12', 'DEV-T02',  50.00,               'APPROVED'),
    ('DEV-G36', 'DEV-T02', 100.00,               'APPROVED'),
    ('DEV-G40', 'DEV-T02', 100.00,               'APPROVED'),
    ('DEV-G41', 'DEV-T02', 100.00,               'APPROVED'),
    ('DEV-G42', 'DEV-T02', 100.00,               'APPROVED'),
    ('DEV-G43', 'DEV-T02', 100.00,               'APPROVED'),

    -- DEV-T03 (DR, base 240 h -> 270 h APPROVED + 15 h DRAFT = 285 h PLANNED = OVER)
    ('DEV-G02', 'DEV-T03', 100.00,               'APPROVED'),
    ('DEV-G06', 'DEV-T03', 100.00,               'APPROVED'),
    ('DEV-G07', 'DEV-T03', 100.00,               'APPROVED'),
    ('DEV-G14', 'DEV-T03', 100.00,               'APPROVED'),
    ('DEV-G15', 'DEV-T03', 100.00,               'APPROVED'),
    ('DEV-G31', 'DEV-T03', 100.00,               'APPROVED'),
    ('DEV-G32', 'DEV-T03', 100.00,               'APPROVED'),
    ('DEV-G33', 'DEV-T03', 100.00,               'APPROVED'),
    ('DEV-G34', 'DEV-T03', 100.00,               'APPROVED'),
    ('DEV-G35', 'DEV-T03', 100.00,               'DRAFT'),

    -- DEV-T04 (DR, base 360 h -> 90 h APPROVED = UNDER)
    ('DEV-G03', 'DEV-T04', 100.00,               'APPROVED'),
    ('DEV-G08', 'DEV-T04', 100.00,               'APPROVED'),
    ('DEV-G16', 'DEV-T04', 100.00,               'APPROVED'),

    -- DEV-T05 (MGR, base 240 h -> 75 h APPROVED + 30 h DRAFT = 105 h PLANNED = UNDER; includes 50% of DEV-G12)
    ('DEV-G12', 'DEV-T05',  50.00,               'APPROVED'),
    ('DEV-G18', 'DEV-T05', 100.00,               'APPROVED'),
    ('DEV-G20', 'DEV-T05', 100.00,               'DRAFT'),
    ('DEV-G26', 'DEV-T05', 100.00,               'APPROVED'),

    -- DEV-T06 (MGR, base 360 h -> 30 h APPROVED + 30 h DRAFT = 60 h PLANNED = UNDER)
    ('DEV-G19', 'DEV-T06', 100.00,               'APPROVED'),
    ('DEV-G27', 'DEV-T06', 100.00,               'DRAFT'),

    -- DEV-T07 (DR, WE, base 360 h -> 60 h APPROVED + 30 h DRAFT = 90 h PLANNED = UNDER)
    ('DEV-G21', 'DEV-T07', 100.00,               'APPROVED'),
    ('DEV-G22', 'DEV-T07', 100.00,               'APPROVED'),
    ('DEV-G37', 'DEV-T07', 100.00,               'APPROVED'),
    ('DEV-G38', 'DEV-T07', 100.00,               'DRAFT'),

    -- DEV-T11 (DR, KSI, base 240 h -> 45 h APPROVED = UNDER)
    ('DEV-G17', 'DEV-T11', 100.00,               'APPROVED'),
    ('DEV-G25', 'DEV-T11', 100.00,               'APPROVED'),

    -- DEV-T14 (MGR, WE, 0.25 FTE, base 135 h -> 60 h APPROVED = UNDER)
    ('DEV-G23', 'DEV-T14', 100.00,               'APPROVED'),
    ('DEV-G39', 'DEV-T14', 100.00,               'APPROVED')
) AS v (group_usos_id, teacher_usos_id, share_percent, status)
JOIN class_groups g ON g.usos_id = v.group_usos_id
JOIN teachers t     ON t.usos_id = v.teacher_usos_id
WHERE NOT EXISTS (
    SELECT 1
    FROM teaching_assignments ta
    WHERE ta.class_group_id = g.id
      AND ta.teacher_id = t.id
      AND ta.status <> 'CANCELLED'
);
