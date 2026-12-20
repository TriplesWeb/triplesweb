-- 운영에는 Hibernate update로 이미 추가된 컬럼과 인덱스가 있다.
-- youtube_id는 필수 컬럼으로 유지하며 소셜 영상의 보관 키를 저장한다.
ALTER TABLE media
    ADD COLUMN IF NOT EXISTS provider VARCHAR(16) NOT NULL DEFAULT 'YOUTUBE',
    ADD COLUMN IF NOT EXISTS provider_post_id VARCHAR(64) NULL,
    ADD COLUMN IF NOT EXISTS source_url VARCHAR(512) NULL,
    ADD UNIQUE INDEX IF NOT EXISTS uk_media_provider_post (provider, provider_post_id);
