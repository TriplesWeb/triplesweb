-- 2단계(Contract): 1단계(#264 앱의 archive.title 미참조 + #266 영상 설명 이전 및 NULL 허용) 배포·안정화 후
-- 더 이상 사용하지 않는 archive.title 열을 삭제한다.
-- archive.title에 걸린 별도 인덱스·FULLTEXT는 없다. 복구는 삭제 직전 archive 테이블 덤프에서만 가능하다.
ALTER TABLE archive
    DROP COLUMN IF EXISTS title;
