-- Removes the sample data of SF-16, SF-42 and SF-45 (usos_id / code starting with "DEV-")
-- and lets the "dev" profile load it again on the next start. Dictionaries and schema stay.
-- Run against the development database only, e.g.:
--   Get-Content backend/docs/dev-sample-data-cleanup.sql | docker exec -i tas-db psql -U tas_user -d tas_db   (PowerShell)
--   docker exec -i tas-db psql -U tas_user -d tas_db < backend/docs/dev-sample-data-cleanup.sql               (bash)
--   psql -U tas_user -h localhost -d tas_db -f backend/docs/dev-sample-data-cleanup.sql                       (local PostgreSQL)
--
-- If records created manually in the application point to sample teachers, groups
-- or units (e.g. change requests, substitutions), the deletes fail on a foreign key;
-- reset the whole database instead (docker compose down -v).

BEGIN;

-- Planning and assignment sample data (SF-42, SF-45): assignments, groups,
-- offerings and planned hours of the sample courses go first.
DELETE FROM teaching_assignments
WHERE class_group_id IN (
          SELECT g.id
          FROM class_groups g
          JOIN course_offerings o ON o.id = g.offering_id
          JOIN courses c ON c.id = o.course_id
          WHERE c.usos_id LIKE 'DEV-%'
      )
   OR teacher_id IN (SELECT id FROM teachers WHERE usos_id LIKE 'DEV-%');

DELETE FROM class_groups
WHERE usos_id LIKE 'DEV-%'
   OR offering_id IN (
          SELECT o.id
          FROM course_offerings o
          JOIN courses c ON c.id = o.course_id
          WHERE c.usos_id LIKE 'DEV-%'
      );

DELETE FROM course_offerings
WHERE course_id IN (SELECT id FROM courses WHERE usos_id LIKE 'DEV-%');

DELETE FROM course_class_hours
WHERE course_id IN (SELECT id FROM courses WHERE usos_id LIKE 'DEV-%');

DELETE FROM courses WHERE usos_id LIKE 'DEV-%';

-- Pensum snapshots (created by SF-40 recalculation) and duties of sample teachers.
DELETE FROM teacher_pensums
WHERE teacher_id IN (SELECT id FROM teachers WHERE usos_id LIKE 'DEV-%');

DELETE FROM teacher_duties
WHERE teacher_id IN (SELECT id FROM teachers WHERE usos_id LIKE 'DEV-%')
   OR duty_type_id IN (SELECT id FROM duty_types WHERE code LIKE 'DEV-%');

DELETE FROM duty_types WHERE code LIKE 'DEV-%';

-- Sample academic year 2026/2027 and its semesters, only if no other data references them.
DELETE FROM semesters s
USING academic_years y
WHERE s.academic_year_id = y.id
  AND y.label = '2026/2027'
  AND NOT EXISTS (SELECT 1 FROM course_offerings o WHERE o.semester_id = s.id);

DELETE FROM academic_years y
WHERE y.label = '2026/2027'
  AND NOT EXISTS (SELECT 1 FROM semesters s WHERE s.academic_year_id = y.id)
  AND NOT EXISTS (SELECT 1 FROM teacher_duties td WHERE td.academic_year_id = y.id)
  AND NOT EXISTS (SELECT 1 FROM teacher_pensums tp WHERE tp.academic_year_id = y.id);

DELETE FROM employments
WHERE teacher_id IN (SELECT id FROM teachers WHERE usos_id LIKE 'DEV-%')
   OR unit_id IN (SELECT id FROM organizational_units WHERE usos_id LIKE 'DEV-%');

DELETE FROM teachers WHERE usos_id LIKE 'DEV-%';

-- Children before parents.
DELETE FROM organizational_units WHERE usos_id LIKE 'DEV-%' AND unit_type = 'DIVISION';
DELETE FROM organizational_units WHERE usos_id LIKE 'DEV-%' AND unit_type = 'DEPARTMENT';
DELETE FROM organizational_units WHERE usos_id LIKE 'DEV-%' AND unit_type = 'FACULTY';

-- Without this row Flyway treats the sample data as not loaded yet.
DELETE FROM flyway_schema_history WHERE script = 'R__dev_sample_data.sql';

COMMIT;
