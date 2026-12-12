package com.example.triplesweb.service;

import com.example.triplesweb.entity.Media;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.infra.YoutubeDataApiClient.ChannelAudience;
import com.example.triplesweb.infra.YoutubeDataApiClient.ChannelVideo;
import com.example.triplesweb.media.MediaHashtags;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class MediaShortsPolicy {
    private static final long LOW_SUBSCRIBER_LIMIT = 10_000;
    private static final Pattern SOCIAL_TAG = Pattern.compile("[#@][\\p{L}\\p{M}\\p{N}_]+");
    private static final Pattern KOREAN_GROUP_TAG = Pattern.compile("#트리플에스(?![\\p{L}\\p{M}\\p{N}_])");
    private static final Pattern ENGLISH_GROUP_TAG = Pattern.compile("#triples(?![\\p{L}\\p{M}\\p{N}_])");
    /** tripleS처럼 S가 대문자인 표기만 그룹명으로 본다. 소문자 triples는 일반 영어 단어다. */
    private static final Pattern STYLIZED_TRIPLES = Pattern.compile("(?<![A-Za-z0-9_])(?i:triple)S(?![A-Za-z0-9_])");
    private static final Pattern TITLE_WORD = Pattern.compile("(?<![\\p{L}\\p{M}\\p{N}_])#?[\\p{L}\\p{M}][\\p{L}\\p{M}\\p{N}_]*");
    private static final Pattern KOREAN_PARTICLE = Pattern.compile("(?<=[가-힣])(?:이랑|에게|와|과|의|이|가|은|는|을|를|도|랑|님|양)$");
    private static final Pattern FAN_MARKER = Pattern.compile(
            "(?<![a-z0-9])fan(?![a-z0-9])|fan[\\s_-]*(?:cam|made|edit)|팬[\\s_-]*(?:캠|메이드|에디트)");
    private static final Pattern NEGATIVE_TITLE = Pattern.compile(
            "논란|열애설|추측|사망|자살|악플|루머|스캔들|불화설|왕따|폭로");
    private static final Pattern UNRELATED_IDENTITY = Pattern.compile(
            "(?:티아라|t[\\s-]*ara)[\\s·_#-]*(?:박)?(?:지연|jiyeon)"
            + "|(?:아나운서[\\s·_#-]*김수민|김수민[\\s·_-]*아나운서)"
            + "|(?:가수[\\s·_-]*(?:린|lyn|수민|sumin)|(?:lyn|sumin)[\\s·_-]*가수)(?![\\p{L}\\p{N}])"
            + "|(?:트로트|트롯)[\\s·_#-]*(?:가수[\\s·_#-]*)?정혜린"
            + "|정혜린[\\s·_#-]*(?:트로트|트롯)|박소현(?:의)?[\\s·_-]*러브[\\s·_-]*레터"
            + "|(?:오마이걸|oh\\s*my\\s*girl|omg)[\\s·_-]*(?:배)?(?:유빈|yubin)"
            + "|동명이인[\\s·_-]*(?:카에데|kaede)|(?:카에데|kaede)[\\s·_-]*동명이인");

    private final YoutubeDataApiClient youtube;

    @Value("${youtube.channel.id:UCJnL-TBcsYrF2SLs7tmiC8Q}")
    private String officialChannelId;

    enum Decision {
        ACCEPTED,
        VIDEO_UNAVAILABLE,
        AUDIENCE_UNAVAILABLE,
        GROUP_REQUIRED,
        MEMBER_REQUIRED,
        UNRELATED,
        FAN_CONTENT,
        NEGATIVE_CONTENT,
        LOW_SUBSCRIBERS;

        boolean needsRetry() {
            return this == VIDEO_UNAVAILABLE || this == AUDIENCE_UNAVAILABLE;
        }
    }

    boolean officialChannel(String channelId) {
        return officialChannelId != null && !officialChannelId.isBlank() && officialChannelId.equals(channelId);
    }

    static Decision audienceDecision(ChannelAudience audience) {
        if (audience == null || !audience.subscriberCountKnown()) return Decision.AUDIENCE_UNAVAILABLE;
        return audience.subscribers() > LOW_SUBSCRIBER_LIMIT ? Decision.ACCEPTED : Decision.LOW_SUBSCRIBERS;
    }

    Map<String, Decision> evaluate(List<ChannelVideo> videos, Set<String> officialUploads, Set<String> memberNames,
                                   Map<String, ChannelAudience> knownAudiences) {
        Map<String, Decision> decisions = new LinkedHashMap<>();
        Map<String, String> channelsToCheck = new LinkedHashMap<>();
        for (ChannelVideo video : videos) {
            if (video == null || video.id() == null) continue;
            Decision decision = metadataDecision(video, officialUploads, memberNames);
            if (decision == Decision.ACCEPTED) channelsToCheck.put(video.id(), video.channelId());
            else decisions.put(video.id(), decision);
        }
        if (channelsToCheck.isEmpty()) return decisions;
        Map<String, ChannelAudience> audiences = knownAudiences != null ? knownAudiences
                : youtube.fetchChannelAudiences(new LinkedHashSet<>(channelsToCheck.values()));
        channelsToCheck.forEach((id, channel) -> decisions.put(id, audienceDecision(audiences.get(channel))));
        return decisions;
    }

    private Decision metadataDecision(ChannelVideo video, Set<String> officialUploads, Set<String> memberNames) {
        if (video.channelId() == null || video.channelId().isBlank()) return Decision.VIDEO_UNAVAILABLE;
        if (officialUploads.contains(video.id()) || officialChannel(video.channelId())) return Decision.ACCEPTED;
        if (video.title() == null || video.title().isBlank() || video.description() == null) return Decision.VIDEO_UNAVAILABLE;
        String title = normalized(video.title());
        String description = normalized(video.description());
        if (!hasGroupName(video.title(), video.description())) return Decision.GROUP_REQUIRED;
        if (UNRELATED_IDENTITY.matcher(title).find() || UNRELATED_IDENTITY.matcher(normalized(video.channelTitle())).find()) {
            return Decision.UNRELATED;
        }
        if (MediaHashtags.reviewedFanChannel(video.channelId()) || FAN_MARKER.matcher(title).find()
                || hasFanTag(description)) return Decision.FAN_CONTENT;
        if (NEGATIVE_TITLE.matcher(title).find()) return Decision.NEGATIVE_CONTENT;
        if (!hasMemberInTitle(title, memberNames)) return Decision.MEMBER_REQUIRED;
        return Decision.ACCEPTED;
    }

    static boolean hasGroupName(String title, String description) {
        return mentionsKoreanGroup(normalized(title)) || mentionsKoreanGroup(normalized(description))
                || mentionsEnglishGroup(title) || mentionsEnglishGroup(description);
    }

    /** 제목의 동명이인·팬 영상·금지 문구. 롱폼 자동 수집에도 쇼츠와 같은 차단을 쓴다. */
    static boolean blockedAutoUpload(ChannelVideo video) {
        if (video == null) return true;
        String title = normalized(video.title());
        String description = normalized(video.description());
        String channel = normalized(video.channelTitle());
        return UNRELATED_IDENTITY.matcher(title).find()
                || UNRELATED_IDENTITY.matcher(channel).find()
                || FAN_MARKER.matcher(title).find()
                || hasFanTag(description)
                || NEGATIVE_TITLE.matcher(title).find()
                || MediaHashtags.reviewedFanChannel(video.channelId());
    }

    private static boolean mentionsKoreanGroup(String value) {
        return KOREAN_GROUP_TAG.matcher(value).find()
                || SOCIAL_TAG.matcher(value).replaceAll(" ").contains("트리플에스");
    }

    private static boolean mentionsEnglishGroup(String value) {
        if (value == null || value.isBlank()) return false;
        if (ENGLISH_GROUP_TAG.matcher(normalized(value)).find()) return true;
        return STYLIZED_TRIPLES.matcher(SOCIAL_TAG.matcher(value).replaceAll(" ")).find();
    }

    private static boolean hasFanTag(String description) {
        return SOCIAL_TAG.matcher(description).results()
                .anyMatch(tag -> tag.group().startsWith("#") && FAN_MARKER.matcher(tag.group()).find());
    }

    private static boolean hasMemberInTitle(String title, Set<String> memberNames) {
        String withoutHandles = SOCIAL_TAG.matcher(title).replaceAll(tag -> tag.group().startsWith("@") ? " " : tag.group());
        return TITLE_WORD.matcher(withoutHandles).results().map(word -> word.group()).anyMatch(word -> {
            if (word.startsWith("#")) return memberNames.contains(word.substring(1));
            return memberNames.contains(word) || memberNames.contains(KOREAN_PARTICLE.matcher(word).replaceFirst(""));
        });
    }

    private static String normalized(String text) {
        return text == null ? "" : Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    }

    Set<String> eligible(List<ChannelVideo> videos, Set<String> officialUploads,
                         Set<String> memberNames, Map<String, ChannelAudience> knownAudiences) {
        Set<String> accepted = new LinkedHashSet<>();
        List<ChannelVideo> published = videos.stream().filter(video -> video != null && !video.liveOrUpcoming()).toList();
        evaluate(published, officialUploads, memberNames, knownAudiences).forEach((id, decision) -> {
            if (decision == Decision.ACCEPTED) accepted.add(id);
        });
        return accepted;
    }

    Set<String> approvedPromotions(Collection<Media> candidates, Set<String> memberNames) {
        if (candidates.isEmpty() || !youtube.hasApiKey()) return Set.of();
        List<String> ids = candidates.stream().map(Media::getYoutubeId).toList();
        return eligible(youtube.fetchChannelVideos(ids), Set.of(), memberNames, null);
    }
}
