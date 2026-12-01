ALTER TABLE calendar_decoration
    ADD COLUMN repeat_yearly BOOLEAN NOT NULL DEFAULT FALSE;

-- 유닛 데뷔일은 Unit.debutDate와 같게 두고, 화면 이름은 지금 유닛 테이블의 unit_name을 쓴다.
INSERT INTO calendar_decoration
    (title, kind, event_date, unit_name, description, color, repeat_yearly)
SELECT seed.title, 'UNIT', seed.event_date, seed.unit_name,
       CONCAT(seed.unit_name, ' 데뷔일'), '#00f5d4', TRUE
FROM (
    SELECT 'AAA 기념일' AS title, '2022-10-28' AS event_date, 'ACID ANGEL OF ASIA' AS unit_name
    UNION ALL SELECT '크리스탈아이즈 기념일', '2023-05-04', '+(KR)ystal Eyes'
    UNION ALL SELECT '러블루션 기념일', '2023-08-17', 'LOVElution'
    UNION ALL SELECT '에볼루션 기념일', '2023-10-11', 'EVOLution'
    UNION ALL SELECT 'NXT 기념일', '2023-12-23', 'Nxt'
    UNION ALL SELECT 'Aria 기념일', '2024-01-15', 'Aria'
    UNION ALL SELECT 'Glow 기념일', '2024-06-21', 'Glow'
    UNION ALL SELECT 'VV 기념일', '2024-10-23', 'Visionary Vision'
    UNION ALL SELECT '∞! 기념일', '2024-11-20', '∞!'
    UNION ALL SELECT 'msnz 기념일', '2025-11-24', 'msnz'
) AS seed
WHERE NOT EXISTS (
    SELECT 1 FROM calendar_decoration existing
    WHERE existing.event_date = seed.event_date
      AND (existing.title = seed.title OR existing.unit_name = seed.unit_name)
);
