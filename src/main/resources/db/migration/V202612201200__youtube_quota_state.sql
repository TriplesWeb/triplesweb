-- 로컬 앱이 공유 DB에서 ddl-auto=update로 먼저 표를 만들었어도 실패하지 않도록 IF NOT EXISTS를 쓴다.
CREATE TABLE IF NOT EXISTS youtube_quota_state (
    quota_day DATE PRIMARY KEY,
    search_list_units BIGINT NOT NULL DEFAULT 0,
    videos_list_units BIGINT NOT NULL DEFAULT 0,
    channels_list_units BIGINT NOT NULL DEFAULT 0,
    playlist_items_list_units BIGINT NOT NULL DEFAULT 0,
    other_units BIGINT NOT NULL DEFAULT 0,
    live_view_units BIGINT NOT NULL DEFAULT 0,
    search_slices_done INT NOT NULL DEFAULT 0,
    last_slice_at DATETIME(6),
    paused_until DATETIME(6),
    updated_at DATETIME(6) NOT NULL
);
