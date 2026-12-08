-- 설명이 비어 있는 영상에 기존 제목을 복사하고 제목 열을 비운다.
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
