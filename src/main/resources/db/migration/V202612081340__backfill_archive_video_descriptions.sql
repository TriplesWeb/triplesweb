-- 설명이 비어 있는 기존 영상에 제목을 복사한다.
UPDATE archive
SET description = title
WHERE media_type = 'VIDEO'
  AND (description IS NULL OR TRIM(description) = '')
  AND title IS NOT NULL
  AND TRIM(title) <> '';
