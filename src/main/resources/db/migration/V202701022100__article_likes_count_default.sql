-- 구버전 앱이 되살린 컬럼에 기본값을 지정해 새 글을 저장할 수 있게 한다.
ALTER TABLE article MODIFY COLUMN IF EXISTS likes_count INT NOT NULL DEFAULT 0;
