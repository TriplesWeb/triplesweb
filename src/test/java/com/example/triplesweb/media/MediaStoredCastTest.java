package com.example.triplesweb.media;

import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.util.MemberPortraitOptions;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MediaStoredCastTest {
    private static final String OFFICIAL = "UCJnL-TBcsYrF2SLs7tmiC8Q";

    @Test
    void matchesHashtagsAndPlainNamesWithoutGluingIntoOtherWords() {
        Artist yooyeon = artist("김유연", "yooyeon", "김유연");
        Artist dahyun = artist("서다현", "dahyun", "김다영");
        Artist yubin = artist("공유빈", "yubin", "공유빈");
        List<Artist> artists = List.of(yooyeon, dahyun, yubin);

        assertThat(MediaStoredCast.match("#김유연 챌린지", "", artists)).containsExactly(yooyeon);
        assertThat(MediaStoredCast.match("연습", "오늘은 김다영", artists)).containsExactly(dahyun);
        assertThat(MediaStoredCast.match("yubin 직캠", "", artists)).containsExactly(yubin);
        assertThat(MediaStoredCast.match("오늘은유연이네", "s5 모음", artists)).isEmpty();
        assertThat(MediaStoredCast.match("설명 없음", "", artists)).isEmpty();
    }

    @Test
    void selectsAllMembersForUnnamedGroupActivity() {
        List<Artist> artists = lineup();
        Artist yooyeon = artists.get(4);

        assertThat(MediaStoredCast.assign(
                "tripleS(트리플에스) 'ASSEMBLE' MV", "", OFFICIAL, "mv", null, OFFICIAL, artists))
                .containsExactlyElementsOf(artists);
        assertThat(MediaStoredCast.assign(
                "tripleS(트리플에스) 'ASSEMBLE' MV #김유연", "", OFFICIAL, "mv", null, OFFICIAL, artists))
                .containsExactly(yooyeon);
        assertThat(MediaStoredCast.assign(
                "tripleS 트리플에스 팬메이드", "", "UCotherchannelxxxx", "contents", null, OFFICIAL, artists))
                .isEmpty();
        assertThat(MediaStoredCast.assign(
                "tripleS 트리플에스 직캠", "", "UCotherchannelxxxx", "fancam", "solo", OFFICIAL, artists))
                .isEmpty();
        assertThat(MediaStoredCast.assign("연습 영상", "", "UCotherchannelxxxx", "contents", null, OFFICIAL, artists))
                .isEmpty();
    }

    private static List<Artist> lineup() {
        List<Artist> artists = new ArrayList<>();
        List<String> names = MemberPortraitOptions.koreanOrder();
        for (int i = 0; i < names.size(); i++) {
            Artist artist = new Artist();
            artist.setName(names.get(i));
            artist.setEngName("member" + i);
            artists.add(artist);
        }
        return artists;
    }

    private static Artist artist(String name, String engName, String realName) {
        Artist artist = new Artist();
        artist.setName(name);
        artist.setEngName(engName);
        artist.setRealName(realName);
        return artist;
    }
}
