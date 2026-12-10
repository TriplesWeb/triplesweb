package com.example.triplesweb.service;

import com.example.triplesweb.entity.Media;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.infra.YoutubeDataApiClient.ChannelAudience;
import com.example.triplesweb.infra.YoutubeDataApiClient.ChannelVideo;
import com.example.triplesweb.media.MediaHashtags;
import com.example.triplesweb.media.MediaSubsection;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class MediaShortsPolicy {
    static final long MIN_AUDIENCE = 10_000;
    private final YoutubeDataApiClient youtube;

    @Value("${youtube.channel.id:UCJnL-TBcsYrF2SLs7tmiC8Q}")
    private String officialChannelId;

    @Value("${media.sync.external-handles:1theKOriginals,SBSKPOP,SBSKPOP_ZOOM,MBCkpop,KBSKpop,Mnet,MnetM2,ALLTHEKPOP,thekpop}")
    private String externalHandles;

    boolean officialChannel(String channelId) {
        return officialChannelId != null && !officialChannelId.isBlank() && officialChannelId.equals(channelId);
    }

    boolean keepExisting(ChannelVideo video, Set<String> memberNames) {
        return officialChannel(video.channelId())
                || (MediaHashtags.qualifiesExternal(video.title(), video.description(), Set.of())
                    && !MediaHashtags.unrelatedOfficialShort(video.title(), video.description(), video.channelTitle(), memberNames));
    }

    Set<String> eligible(List<ChannelVideo> videos, Set<String> officialUploads, Set<String> allowedChannels,
                         Set<String> memberNames, Map<String, ChannelAudience> knownAudiences) {
        Set<String> accepted = new HashSet<>();
        var external = videos.stream().filter(video -> video != null && video.id() != null && !video.liveOrUpcoming())
                .filter(video -> {
                    if (!officialUploads.contains(video.id()) && !officialChannel(video.channelId())) return true;
                    accepted.add(video.id());
                    return false;
                })
                .filter(video -> video.channelId() != null && !video.channelId().isBlank()
                        && video.viewCount() != null && video.viewCount() >= MIN_AUDIENCE)
                .filter(video -> MediaHashtags.hasTripleSGroupHashtag(video.title(), video.description()))
                .filter(video -> !MediaHashtags.reviewedFanChannel(video.channelId())
                        && !MediaHashtags.unrelatedOfficialShort(video.title(), video.description(), video.channelTitle(), memberNames))
                .toList();
        if (external.isEmpty()) return accepted;
        Map<String, ChannelAudience> audiences = knownAudiences != null ? knownAudiences : youtube.fetchChannelAudiences(
                external.stream().map(ChannelVideo::channelId).distinct().toList());
        for (ChannelVideo video : external) {
            ChannelAudience audience = audiences.get(video.channelId());
            if (audience == null || audience.subscribers() < MIN_AUDIENCE
                    || MediaHashtags.looksFanUpload(video.title(), video.description(), video.channelTitle(), audience.description())) continue;
            if (allowedChannels.contains(video.channelId()) || MediaSubsection.isMemberChannel(video.channelId())
                    || MediaHashtags.officialCollaborationChannels().contains(video.channelId())
                    || MediaHashtags.channelNameEndsWithOfficial(video.channelTitle())
                    || MediaHashtags.hasPublisherEvidence(video.channelId(), audience.description(), video.description())) {
                accepted.add(video.id());
            }
        }
        return accepted;
    }

    Set<String> approvedPromotions(Collection<Media> candidates, Set<String> memberNames) {
        Set<String> accepted = new HashSet<>();
        List<String> check = candidates.stream().filter(row -> {
            if (!officialChannel(row.getChannelId())) return true;
            accepted.add(row.getYoutubeId());
            return false;
        }).map(Media::getYoutubeId).toList();
        if (check.isEmpty() || !youtube.hasApiKey()) return accepted;
        List<ChannelVideo> videos = youtube.fetchChannelVideos(check);
        if (videos.isEmpty()) return accepted;
        Set<String> allowed = new HashSet<>();
        for (String handle : externalHandles.split(",")) {
            if (handle.isBlank()) continue;
            String id = youtube.resolveChannelId(handle.trim());
            if (id != null && !id.isBlank()) allowed.add(id.trim());
        }
        accepted.addAll(eligible(videos, Set.of(), allowed, memberNames, null));
        return accepted;
    }
}
