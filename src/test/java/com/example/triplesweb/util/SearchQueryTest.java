package com.example.triplesweb.util;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class SearchQueryTest {
    @Test void normalizesSpaceCaseWidthAndPunctuation() {
        var query = SearchQuery.of(" ＮＸＴ, 기념일 ");
        assertThat(query.tokens()).containsExactly("nxt", "기념일");
        assertThat(query.matches("NXT", "유닛 기념일")).isTrue();
        assertThat(SearchQuery.of("크리스탈아이즈").matches("크리스탈 아이즈")).isTrue();
        assertThat(SearchQuery.of("Girls Never Die").phraseIn("Girls Never Die (JP)")).isTrue();
    }

    @Test void shortMemberNumbersDoNotMatchPrefixes() {
        assertThat(SearchQuery.of("S1").matches("S12")).isFalse();
        assertThat(SearchQuery.of("S1").matches("S12, S1")).isTrue();
    }

    @Test void escapesLikeMetacharacters() {
        assertThat(SearchQuery.likePattern("x%_\\y")).isEqualTo("%x\\%\\_\\\\y%");
    }

    @Test void keepsPunctuationNamesAndEquivalentSpellings() {
        assertThat(SearchQuery.of("###").matches("###")).isTrue();
        assertThat(SearchQuery.of("⟡").matches("⟡")).isTrue();
        assertThat(SearchQuery.of("∞!").matches("∞!")).isTrue();
        assertThat(SearchQuery.of("@%").matches("@%")).isTrue();
        assertThat(SearchQuery.of("@%").matches("100%")).isFalse();
        assertThat(SearchQuery.of("+(KR)ystal Eyes").matches("+(KR)ystal Eyes")).isTrue();
        assertThat(SearchQuery.of("krystal").matches("+(KR)ystal Eyes")).isTrue();
        assertThat(SearchQuery.of("LOVE&POP").matches("LOVE & POP")).isTrue();
        assertThat(SearchQuery.of("Girls' Capitalism").matches("girls capitalism")).isTrue();
        assertThat(SearchQuery.of("크리스탈아이즈").exact("크리스탈 아이즈")).isTrue();
        assertThat(SearchQuery.of("크리스탈아이즈").rank("크리스탈 아이즈")).isZero();
    }

    @Test void indexedFieldsKeepTheSameMatchResults() {
        var query = SearchQuery.of("Girls' Capitalism");
        var field = SearchQuery.index("girls capitalism");
        assertThat(query.matches(field)).isEqualTo(query.matches("girls capitalism"));
        assertThat(query.phraseIn(field)).isEqualTo(query.phraseIn("girls capitalism"));
        assertThat(SearchQuery.of("S1").matches(SearchQuery.index("S12"))).isFalse();
        assertThat(SearchQuery.of("###").matches(SearchQuery.index("###"))).isTrue();
    }
}
