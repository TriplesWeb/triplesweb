package com.example.triplesweb.util;

import com.example.triplesweb.entity.Artist;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MemberTextLinksTest {
    @Test
    void linksTheFullNameAndLeavesTheShorterPieceInsideItAlone() {
        List<MemberTextLinks.Alias> aliases = MemberTextLinks.aliases(List.of(member(5L, "김유연", "yooyeon")));

        String heading = MemberTextLinks.html("김유연과 Yooyeon, 유연 S5", aliases, true);

        assertThat(heading).isEqualTo(
                "<a class=\"media-member-link\" href=\"/about/members/5\">김유연</a>과 "
                        + "<a class=\"media-member-link\" href=\"/about/members/5\">Yooyeon</a>, "
                        + "<a class=\"media-member-link\" href=\"/about/members/5\">유연</a> S5");
        assertThat(MemberTextLinks.html("김유연", aliases, false)).isEqualTo(
                "<span class=\"media-member-link\" role=\"link\" tabindex=\"0\" data-member-href=\"/about/members/5\">김유연</span>");
    }

    @Test
    void escapesTheRestOfTheSentence() {
        Artist lynn = member(17L, "린", "lynn");
        List<MemberTextLinks.Alias> aliases = MemberTextLinks.aliases(List.of(lynn));

        assertThat(MemberTextLinks.html("린 <script>", aliases, true)).isEqualTo("린 &lt;script&gt;");
        assertThat(MemberTextLinks.html("Lynnwood", aliases, true)).isEqualTo("Lynnwood");
        assertThat(MemberTextLinks.html("Lynn!", aliases, true)).isEqualTo(
                "<a class=\"media-member-link\" href=\"/about/members/17\">Lynn</a>!");
    }

    private static Artist member(long id, String name, String engName) {
        Artist artist = new Artist();
        artist.setArtistId(id);
        artist.setName(name);
        artist.setEngName(engName);
        return artist;
    }
}
