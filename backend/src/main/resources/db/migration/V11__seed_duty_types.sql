-- SF-47: TEMP initial duty_types dictionary for pensum reductions.
--
-- TEMP default_reduction_hours values awaiting Product Owner confirmation:
--   * DEAN                    (ADMINISTRATIVE):   120.00 h
--   * VICE_DEAN               (ADMINISTRATIVE):    90.00 h
--   * HEAD_OF_DEPARTMENT      (ADMINISTRATIVE):    45.00 h
--   * HEAD_OF_DIVISION        (ADMINISTRATIVE):    30.00 h
--   * RESEARCH_PROJECT_LEADER (RESEARCH_PROJECT):  60.00 h
--   * OTHER_DUTY              (OTHER):             NULL (set manually per duty)

INSERT INTO duty_types (code, name, category, default_reduction_hours)
VALUES
    ('DEAN',                    'dziekan',                      'ADMINISTRATIVE',   120.00),
    ('VICE_DEAN',               'prodziekan',                   'ADMINISTRATIVE',    90.00),
    ('HEAD_OF_DEPARTMENT',      'kierownik katedry',            'ADMINISTRATIVE',    45.00),
    ('HEAD_OF_DIVISION',        'kierownik zakładu',            'ADMINISTRATIVE',    30.00),
    ('RESEARCH_PROJECT_LEADER', 'kierownik projektu badawczego','RESEARCH_PROJECT',  60.00),
    ('OTHER_DUTY',              'inne obowiązki',               'OTHER',             NULL)
ON CONFLICT (code) DO NOTHING;
