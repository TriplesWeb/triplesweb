-- 1단계(Expand): 설명이 비어 있는 영상에 기존 제목을 복사하고 영상의 제목 열을 비운다.
-- 새 앱이 title 열 없이 INSERT/UPDATE 할 수 있도록 title 열을 NULL 허용·기본값 ''으로 완화한다.
-- title 열 삭제(Contract)는 1단계 배포·안정화 후 후속 마이그레이션에서 수행한다.
UPDATE archive
SET description = CASE
        WHEN (description IS NULL OR TRIM(description) = '')
             AND title IS NOT NULL AND TRIM(title) <> ''
        THEN title
        ELSE description
    END,
    title = ''
WHERE media_type = 'VIDEO'
  AND (title IS NULL OR CHAR_LENGTH(title) > 0);

ALTER TABLE archive
    MODIFY COLUMN title VARCHAR(255) NULL DEFAULT '';
