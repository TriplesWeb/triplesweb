CREATE TABLE youtube_quota_state (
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
