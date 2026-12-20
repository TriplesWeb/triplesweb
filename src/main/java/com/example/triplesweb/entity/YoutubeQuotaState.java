package com.example.triplesweb.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "youtube_quota_state")
public class YoutubeQuotaState {
    @Id
    @Column(name = "quota_day")
    private LocalDate quotaDay;
    @Column(name = "search_list_units", nullable = false)
    private long searchListUnits;
    @Column(name = "videos_list_units", nullable = false)
    private long videosListUnits;
    @Column(name = "channels_list_units", nullable = false)
    private long channelsListUnits;
    @Column(name = "playlist_items_list_units", nullable = false)
    private long playlistItemsListUnits;
    @Column(name = "other_units", nullable = false)
    private long otherUnits;
    @Column(name = "live_view_units", nullable = false)
    private long liveViewUnits;
    @Column(name = "search_slices_done", nullable = false)
    private int searchSlicesDone;
    @Column(name = "last_slice_at")
    private LocalDateTime lastSliceAt;
    @Column(name = "paused_until")
    private LocalDateTime pausedUntil;
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected YoutubeQuotaState() {}
}
