package com.example.triplesweb.service;

import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.infra.YoutubeDataApiClient.ChannelAudience;
import com.example.triplesweb.infra.YoutubeDataApiClient.ChannelVideo;
import com.example.triplesweb.media.MediaHashtags;
import com.example.triplesweb.media.MediaSubsection;
import com.example.triplesweb.media.OtherIdolNames;
import com.example.triplesweb.util.YoutubeIdExtractor;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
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
    private static final Pattern ENGLISH_GROUP_TAG = Pattern.compile("#(?i:triple)S(?![\\p{L}\\p{M}\\p{N}_])");
    /** tripleS처럼 S가 대문자인 표기만 그룹명으로 본다. 소문자 triples는 일반 영어 단어다. */
    private static final Pattern STYLIZED_TRIPLES = Pattern.compile("(?<![A-Za-z0-9_])(?i:triple)S(?![A-Za-z0-9_])");
    private static final Pattern TITLE_WORD = Pattern.compile("(?<![\\p{L}\\p{M}\\p{N}_])#?[\\p{L}\\p{M}][\\p{L}\\p{M}\\p{N}_]*");
    private static final Pattern KOREAN_PARTICLE = Pattern.compile("(?<=[가-힣])(?:이랑|에게|와|과|의|이|가|은|는|을|를|도|랑|님|양)$");
    private static final Pattern FAN_MARKER = Pattern.compile(
            "#fan(?![a-z0-9])|fan[\\s_-]*(?:cam|made|edit)|팬[\\s_-]*(?:캠|메이드|에디트)");
    private static final Pattern NEGATIVE_TITLE = Pattern.compile(
            "논란|열애설|추측|사망|자살|악플|루머|스캔들|불화설|왕따|폭로");
    private static final Pattern SEXUAL = Pattern.compile(
            "섹시|글래머|글래머러스|야한|야릇|에로틱|에로|노출|비키니|란제리|속옷|슴가|밑가슴|가슴골|탈의|벗방|19금|음란|야동|야설|섹드립"
                    + "|sexy|glamour|glamorous|lingerie|bikini|cleavage");
    private static final Pattern FANCAM_UPLOAD = Pattern.compile("(?i)(?<![a-z0-9])fan[\\s_-]*cam(?![a-z0-9])|팬캠");
    private static final Set<String> BROADCAST_CHANNELS = Set.of(
            MediaSubsection.THE_SHOW_CHANNEL,
            MediaSubsection.SHOW_CHAMP_CHANNEL,
            MediaSubsection.MCOUNTDOWN_CHANNEL,
            MediaSubsection.MUSIC_BANK_CHANNEL,
            MediaSubsection.MUSIC_CORE_CHANNEL,
            MediaSubsection.INKIGAYO_CHANNEL);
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
        SEXUAL_CONTENT,
        OTHER_IDOL,
        FANCAM_CHANNEL,
        UNDESIGNATED_SHORT,
        GROUP_TAG_REQUIRED,
        SOURCE_REQUIRED,
        LOW_SUBSCRIBERS;

        boolean needsRetry() {
            return this == VIDEO_UNAVAILABLE || this == AUDIENCE_UNAVAILABLE;
        }
    }

    boolean officialChannel(String channelId) {
        return officialChannelId != null && !officialChannelId.isBlank() && officialChannelId.equals(channelId);
    }

    static boolean contentChecksExemptChannel(String channelId) {
        return MediaSubsection.CHAEYEON_CHANNEL.equals(channelId);
    }

    boolean passesGroupRequirement(ChannelVideo video) {
        return officialChannel(video.channelId()) || contentChecksExemptChannel(video.channelId())
                || hasBothGroupMarks(video.title(), video.description());
    }

    static Decision audienceDecision(ChannelAudience audience) {
        if (audience == null || !audience.subscriberCountKnown()) return Decision.AUDIENCE_UNAVAILABLE;
        return audience.subscribers() > LOW_SUBSCRIBER_LIMIT ? Decision.ACCEPTED : Decision.LOW_SUBSCRIBERS;
    }

    Map<String, Decision> evaluate(List<ChannelVideo> videos, Set<String> officialUploads, Set<String> memberNames,
                                   Map<String, ChannelAudience> knownAudiences) {
        return evaluate(videos, officialUploads, memberNames, knownAudiences, Set.of(), Set.of());
    }

    Map<String, Decision> evaluate(List<ChannelVideo> videos, Set<String> officialUploads, Set<String> memberNames,
                                   Map<String, ChannelAudience> knownAudiences, Set<String> allowedChannels,
                                   Set<String> fancamChannels) {
        Map<String, Decision> decisions = new LinkedHashMap<>();
        Map<String, String> channelsToCheck = new LinkedHashMap<>();
        for (ChannelVideo video : videos) {
            if (video == null || video.id() == null) continue;
            Decision decision = admit(video, true, officialUploads, memberNames, allowedChannels, fancamChannels);
            if (decision == Decision.ACCEPTED && !contentChecksExemptChannel(video.channelId())) channelsToCheck.put(video.id(), video.channelId());
            else decisions.put(video.id(), decision);
        }
        if (channelsToCheck.isEmpty()) return decisions;
        Map<String, ChannelAudience> audiences = knownAudiences != null ? knownAudiences
                : youtube.fetchChannelAudiences(new LinkedHashSet<>(channelsToCheck.values()));
        channelsToCheck.forEach((id, channel) -> decisions.put(id, audienceDecision(audiences.get(channel))));
        return decisions;
    }

    /**
     * 기본 조건은 제목·설명에 트리플에스와 tripleS가 모두 있고(해시태그·본문 표기 포함) 내용 차단에 걸리지 않는 것이다.
     * 채널별 예외: 김채연 채널은 그룹 표기·내용·멤버명 검사를 면제해 라이브·예정과 제목 누락만 거절한다.
     * 공식 채널은 두 그룹 표기와 쇼츠 멤버명을 면제하며, 정하연·방송·허용 채널은 쇼츠 지정 채널로 인정하고 쇼츠 멤버명을 면제한다.
     * 그 밖의 검토된 발행 채널은 쇼츠에서 멤버명을 계속 요구한다. 구독자 수와 출처 조건은 호출하는 쪽에서 이어서 본다.
     */
    Decision admit(ChannelVideo video, boolean shorts, Set<String> officialUploads, Set<String> memberNames,
                   Set<String> allowedChannels, Set<String> fancamChannels) {
        if (video != null && contentChecksExemptChannel(video.channelId())) return designatedDecision(video);
        if (video == null || video.liveOrUpcoming() || video.channelId() == null || video.channelId().isBlank()
                || video.title() == null || video.title().isBlank() || video.description() == null) {
            return Decision.VIDEO_UNAVAILABLE;
        }
        boolean official = officialChannel(video.channelId());
        if (!passesGroupRequirement(video)) return Decision.GROUP_TAG_REQUIRED;
        String title = normalized(video.title());
        String description = normalized(video.description());
        String channel = normalized(video.channelTitle());
        String copy = title + "\n" + description;
        if (SEXUAL.matcher(copy).find()) return Decision.SEXUAL_CONTENT;
        if (UNRELATED_IDENTITY.matcher(title).find() || UNRELATED_IDENTITY.matcher(description).find()
                || UNRELATED_IDENTITY.matcher(channel).find()) return Decision.UNRELATED;
        if (MediaHashtags.reviewedFanChannel(video.channelId()) || FAN_MARKER.matcher(copy).find()
                || MediaHashtags.looksFanMade(title, description)
                || MediaHashtags.looksFanUpload(title, description, channel, null)
                || hasFanTag(description) || hasFanTag(title)) return Decision.FAN_CONTENT;
        if (NEGATIVE_TITLE.matcher(copy).find()) return Decision.NEGATIVE_CONTENT;
        if (MediaHashtags.taggedOtherKpopAct(video.title(), video.description(), memberNames)
                || MediaHashtags.taggedArtistAccount(copy)) return Decision.OTHER_IDOL;
        boolean designated = designatedShortChannel(video.channelId(), allowedChannels);
        if ((shorts && title.contains("직캠"))
                || (!designated && fancamChannels != null && fancamChannels.contains(video.channelId()))) {
            return Decision.FANCAM_CHANNEL;
        }
        if (!shorts) {
            if (!official && OtherIdolNames.inTitle(video.title())
                    && !MediaHashtags.mentionsGroupOutsideTags(video.title())) return Decision.OTHER_IDOL;
            return Decision.ACCEPTED;
        }
        if (!designated) return Decision.UNDESIGNATED_SHORT;
        if (official || MediaSubsection.HAYEON_CHANNEL.equals(video.channelId())
                || broadcastOrAllowedChannel(video.channelId(), allowedChannels)) return Decision.ACCEPTED;
        Set<String> names = memberNames == null ? Set.of() : memberNames;
        if (!hasMemberInTitle(title, names) && !hasMemberInTitle(description, names)) return Decision.MEMBER_REQUIRED;
        return Decision.ACCEPTED;
    }

    /** 지정 계정 판정: 라이브·예정과 제목을 확인할 수 없는 영상만 거절한다. */
    Decision designatedDecision(ChannelVideo video) {
        return video == null || video.liveOrUpcoming()
                || YoutubeIdExtractor.missingTitle(video.title())
                ? Decision.VIDEO_UNAVAILABLE : Decision.ACCEPTED;
    }

    /** 검증한 형식·출처만 받아 신규 저장과 읽기 전용 검증에 같은 통과 기준을 적용한다. */
    Decision autoDecision(ChannelVideo video, ChannelAudience audience, boolean checkShort, boolean platformShort,
                          boolean separateSource, Set<String> members, Set<String> allowed, Set<String> fancam) {
        if (video == null || video.liveOrUpcoming() || video.channelId() == null || video.channelId().isBlank()) {
            return Decision.VIDEO_UNAVAILABLE;
        }
        if (contentChecksExemptChannel(video.channelId())) return designatedDecision(video);
        Decision counts = audienceDecision(audience);
        if (counts != Decision.ACCEPTED) return counts;
        Decision decision = admit(video, checkShort, Set.of(), members, allowed, fancam);
        if (decision != Decision.ACCEPTED || officialChannel(video.channelId())) return decision;
        if (MediaHashtags.looksFanUpload(video.title(), video.description(), video.channelTitle(), audience.description())) {
            return Decision.FAN_CONTENT;
        }
        if (!platformShort && !separateSource && !allowed.contains(video.channelId())
                && !MediaHashtags.channelNameEndsWithOfficial(video.channelTitle())) return Decision.SOURCE_REQUIRED;
        return Decision.ACCEPTED;
    }

    boolean designatedShortChannel(String channelId, Set<String> allowedChannels) {
        if (channelId == null || channelId.isBlank()) return false;
        return officialChannel(channelId) || MediaSubsection.HAYEON_CHANNEL.equals(channelId)
                || broadcastOrAllowedChannel(channelId, allowedChannels) || MediaHashtags.reviewedOriginalChannel(channelId);
    }

    private static boolean broadcastOrAllowedChannel(String channelId, Set<String> allowedChannels) {
        return BROADCAST_CHANNELS.contains(channelId) || (allowedChannels != null && allowedChannels.contains(channelId));
    }

    public static boolean hasBothGroupMarks(String title, String description) {
        String raw = (title == null ? "" : title) + "\n" + (description == null ? "" : description);
        return mentionsKoreanGroup(normalized(raw)) && mentionsEnglishGroup(raw);
    }

    public static boolean fancamUpload(String title, String description) {
        return FANCAM_UPLOAD.matcher(normalized(title) + "\n" + normalized(description)).find();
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
        String copy = title + "\n" + description;
        return SEXUAL.matcher(copy).find()
                || UNRELATED_IDENTITY.matcher(title).find()
                || UNRELATED_IDENTITY.matcher(description).find()
                || UNRELATED_IDENTITY.matcher(channel).find()
                || FAN_MARKER.matcher(copy).find()
                || hasFanTag(description)
                || hasFanTag(title)
                || NEGATIVE_TITLE.matcher(copy).find()
                || fancamUpload(video.title(), video.description())
                || MediaHashtags.reviewedFanChannel(video.channelId());
    }

    private static boolean mentionsKoreanGroup(String value) {
        return KOREAN_GROUP_TAG.matcher(value).find()
                || SOCIAL_TAG.matcher(value).replaceAll(" ").contains("트리플에스");
    }

    private static boolean mentionsEnglishGroup(String value) {
        if (value == null || value.isBlank()) return false;
        if (ENGLISH_GROUP_TAG.matcher(value).find()) return true;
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
        return eligible(videos, officialUploads, memberNames, knownAudiences, Set.of(), Set.of());
    }

    Set<String> eligible(List<ChannelVideo> videos, Set<String> officialUploads,
                         Set<String> memberNames, Map<String, ChannelAudience> knownAudiences,
                         Set<String> allowedChannels, Set<String> fancamChannels) {
        Set<String> accepted = new LinkedHashSet<>();
        List<ChannelVideo> published = videos.stream().filter(video -> video != null && !video.liveOrUpcoming()).toList();
        evaluate(published, officialUploads, memberNames, knownAudiences, allowedChannels, fancamChannels)
                .forEach((id, decision) -> {
            if (decision == Decision.ACCEPTED) accepted.add(id);
        });
        return accepted;
    }
}
