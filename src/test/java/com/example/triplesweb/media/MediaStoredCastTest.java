package com.example.triplesweb.media;

import com.example.triplesweb.entity.Artist;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MediaStoredCastTest {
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

    private static Artist artist(String name, String engName, String realName) {
        Artist artist = new Artist();
        artist.setName(name);
        artist.setEngName(engName);
        artist.setRealName(realName);
        return artist;
    }
}
