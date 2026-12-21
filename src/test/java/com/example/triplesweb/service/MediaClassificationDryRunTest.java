package com.example.triplesweb.service;

import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.infra.YoutubeDataApiClient.ChannelAudience;
import com.example.triplesweb.infra.YoutubeDataApiClient.ChannelVideo;
import com.example.triplesweb.media.MediaGroupMentions;
import com.example.triplesweb.media.MediaHashtags;
import com.example.triplesweb.media.MediaKeywordPlacement.Tab;
import com.example.triplesweb.media.MediaSubsection;
import com.example.triplesweb.media.MediaUploadPlacement;
import com.example.triplesweb.util.MemberPortraitOptions;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** scripts/tests/media-classify-snapshot.py로 받은 공개 스냅샷만 읽는다. 네트워크와 DB 연결은 없다. */
@EnabledIfEnvironmentVariable(named = "MEDIA_CLASSIFY_SNAPSHOT", matches = ".+")
class MediaClassificationDryRunTest {
    @Test
    void classifySnapshot() throws Exception {
        var mapper = new ObjectMapper().disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        Path file = Path.of(System.getenv("MEDIA_CLASSIFY_SNAPSHOT"));
        var data = mapper.readTree(file.toFile());
        var tabs = List.of(mapper.treeToValue(data.get("tabs"), Tab[].class));
        assertThat(tabs).isNotEmpty();
        List<Object[]> dates = new ArrayList<>();
        for (var row : data.get("rows")) {
            dates.add(new Object[]{row.path("tab").asText(), row.path("subsection").asText(""),
                    row.path("publishedOn").asText("")});
        }
        var rules = new MediaUploadPlacement(tabs, dates, LocalDate.now(ZoneId.of("Asia/Seoul")));
        var channels = data.get("channels");
        var policy = new MediaShortsPolicy(null);
        ReflectionTestUtils.setField(policy, "officialChannelId", channels.get("triplescosmos").asText());
        var allowed = Set.of(channels.get("MBCkpop").asText(), channels.get("KBSKpop").asText());
        var shorts = Set.copyOf(List.of(mapper.treeToValue(data.get("shorts"), String[].class)));
        var playlist = Set.copyOf(List.of(mapper.treeToValue(data.get("sources").get("MV"), String[].class)));
        var groups = new ArrayList<MediaGroupMentions.Group>();
        for (JsonNode group : data.get("groups")) {
            groups.add(new MediaGroupMentions.Group(group.get("label").asText(),
                    List.of(mapper.treeToValue(group.get("members"), String[].class))));
        }
        var units = MediaGroupMentions.prepare(groups);
        List<Artist> artists = MemberPortraitOptions.koreanOrder().stream().map(name -> {
            Artist artist = new Artist();
            artist.setName(name);
            return artist;
        }).toList();
        var names = MediaHashtags.externalMemberTags(artists);
        Map<String, Object> output = new LinkedHashMap<>();
        for (JsonNode item : data.get("videos")) {
            var video = mapper.treeToValue(item, ChannelVideo.class);
            String channel = video.channelId();
            var audience = mapper.treeToValue(data.get("audiences").get(channel), ChannelAudience.class);
            boolean portrait = shorts.contains(video.id());
            var decision = !item.get("publicVideo").asBoolean() ? MediaShortsPolicy.Decision.VIDEO_UNAVAILABLE
                    : policy.autoDecision(video, audience, portrait, portrait, MediaSubsection.isMemberChannel(channel),
                            names, allowed, Set.of());
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("decision", decision);
            if (decision == MediaShortsPolicy.Decision.ACCEPTED) {
                var groupMembers = MediaGroupMentions.membersIn(video.title(), video.description(), units);
                var cast = MediaChannelSyncService.resolveCast(video, artists, groupMembers);
                result.put("cast", cast.stream().map(Artist::getName).toList());
                result.put("destination", rules.place(new MediaUploadPlacement.Upload(video.title(), video.description(),
                        channel, policy.officialChannel(channel), portrait, playlist.contains(video.id()),
                        MediaChannelSyncService.placementCastSize(video, artists, cast, groupMembers))));
            }
            output.put(video.id(), result);
        }
        assertThat(output).isNotEmpty();
        mapper.writeValue(file.resolveSibling("classifications.json").toFile(), output);
    }
}
