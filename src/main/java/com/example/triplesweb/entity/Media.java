package com.example.triplesweb.entity;

import com.example.triplesweb.media.MediaProvider;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.DynamicUpdate;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 유튜브 미디어 카탈로그. 멤버 연결은 main의 media_artist 관계 테이블을 사용한다.
 */
@Entity
@DynamicUpdate
@Table(
        name = "media",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_media_youtube", columnNames = "youtube_id"),
                @UniqueConstraint(name = "uk_media_provider_post", columnNames = {"provider", "provider_post_id"})
        },
        indexes = @Index(name = "idx_media_tab_sort", columnList = "tab, sort_order")
)
@Getter
@Setter
@ToString
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Media {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 32)
    private String youtubeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    @Builder.Default
    private MediaProvider provider = MediaProvider.YOUTUBE;

    @Column(length = 64)
    private String providerPostId;

    @Column(length = 512)
    private String sourceUrl;

    @Column(length = 400)
    private String videoUrl;

    @Column(length = 400)
    private String coverUrl;

    @Transient
    public boolean isSocial() {
        return providerPostId != null;
    }

    @Transient
    public MediaProvider effectiveProvider() {
        return isSocial() ? provider : MediaProvider.YOUTUBE;
    }

    @Column(nullable = false, length = 32)
    private String tab;

    @Column(nullable = false, length = 255)
    private String mediaTitle;

    @Column(nullable = false, length = 32)
    private String mediaDur;

    @Column(nullable = false)
    @Builder.Default
    private Long viewCount = 0L;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false)
    @Builder.Default
    private Long sortOrder = 0L;

    @Column(name = "published_on")
    private LocalDate publishedOn;

    @Column(name = "channel_id", length = 64)
    private String channelId;

    /** 관리자가 지정한 속탭. 여러 개면 쉼표로 잇는다. null이면 제목·채널로 가른다. 빈 문자열은 전체라 속탭 이름을 붙이지 않는다. */
    @Column(length = 255)
    private String subsection;

    @Column(name = "curated_external", nullable = false)
    private boolean curatedTab;

    @Column(nullable = false)
    private boolean adminClassified;

    @Version
    @Column(nullable = false)
    private long version;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "media_artist",
            joinColumns = @JoinColumn(name = "media_id"),
            inverseJoinColumns = @JoinColumn(name = "artist_id")
    )
    @Builder.Default
    @ToString.Exclude
    private Set<Artist> artists = new LinkedHashSet<>();

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "media_unit", joinColumns = @JoinColumn(name = "media_id"))
    @Column(name = "unit_id", nullable = false)
    @ToString.Exclude
    @Builder.Default
    private Set<Long> unitIds = new LinkedHashSet<>();

    @Transient
    public String getArtistNames() {
        if (artists == null || artists.isEmpty()) return "";
        return artists.stream().map(Artist::getName).sorted(String.CASE_INSENSITIVE_ORDER).collect(Collectors.joining(","));
    }
}
