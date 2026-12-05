-- 일정 상세 설명. 기존 행은 비워 둔다.
ALTER TABLE schedule ADD COLUMN IF NOT EXISTS description TEXT;
