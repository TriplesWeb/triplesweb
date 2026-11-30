-- Add the two newly confirmed unit anniversaries. Existing rows are left untouched.
INSERT INTO calendar_decoration
    (title, kind, event_date, unit_name, description, image_url, color, repeat_yearly)
SELECT seed.title, 'UNIT', seed.event_date, seed.unit_name,
       CONCAT(seed.unit_name, ' 기념일'), seed.image_url, '#00f5d4', TRUE
FROM (
    SELECT 'Acid eyes 기념일' AS title, DATE('2023-07-06') AS event_date,
           'Acid eyes' AS unit_name, '/images/unit-logos/acid-eyes.png' AS image_url
    UNION ALL
    SELECT '@%(Alphie) 기념일', DATE('2025-09-03'),
           '@%(Alphie)', '/images/unit-logos/alphie.png'
) AS seed
WHERE NOT EXISTS (
    SELECT 1 FROM calendar_decoration existing
    WHERE existing.title = seed.title
      AND existing.event_date = seed.event_date
);
