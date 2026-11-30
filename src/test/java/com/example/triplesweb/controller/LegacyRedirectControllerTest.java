package com.example.triplesweb.controller;

import java.net.URI;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LegacyRedirectControllerTest {
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new LegacyRedirectController()).build();

    @ParameterizedTest
    @MethodSource("paths")
    void permanentlyRedirectsWithTheOriginalQuery(String path, String target) throws Exception {
        String query = "q=A%2bb+%20&member=1&member=2";
        mvc.perform(get(URI.create(path + "?" + query)))
                .andExpect(status().isMovedPermanently())
                .andExpect(redirectedUrl(target + (target.contains("?") ? "&" : "?") + query));
    }

    static Stream<Arguments> paths() {
        return Stream.of(
                Arguments.of("/main", "/"),
                Arguments.of("/triples/overview", "/about"),
                Arguments.of("/triples/members", "/about/members"),
                Arguments.of("/triples/artist", "/about/members"),
                Arguments.of("/triples/album", "/about/albums"),
                Arguments.of("/triples/unit", "/about/units"),
                Arguments.of("/triples/chemistry", "/about/chemistry"),
                Arguments.of("/triples/chemistry-en", "/about/chemistry?lang=en"),
                Arguments.of("/triples/chemistry/picker", "/about/chemistry/picker"),
                Arguments.of("/cosmo/objekt", "/cosmo/objekts"),
                Arguments.of("/cosmo/objekt/more", "/cosmo/objekts/more"),
                Arguments.of("/cosmo/objekt/pulse", "/cosmo/objekts/pulse"),
                Arguments.of("/cosmo/objekt/favorites", "/cosmo/objekts/favorites"),
                Arguments.of("/cosmo/objekt/supplies", "/cosmo/objekts/supplies"),
                Arguments.of("/cosmo/transfers", "/cosmo/objekts/transfers"),
                Arguments.of("/cosmo/collection/suggest", "/cosmo/profiles/suggest"),
                Arguments.of("/gravity", "/cosmo/gravity"),
                Arguments.of("/archive", "/media/archive"),
                Arguments.of("/archive/all", "/media/archive/all"),
                Arguments.of("/archive/admin-forms", "/media/archive/admin-forms"),
                Arguments.of("/archive/image_archive", "/media/archive"),
                Arguments.of("/archive/video_archive", "/media/archive?type=video"),
                Arguments.of("/archive/image_archive/all", "/media/archive/all"),
                Arguments.of("/archive/video_archive/all", "/media/archive/all"),
                Arguments.of("/media", "/media/official"),
                Arguments.of("/media_new", "/media/official/new"),
                Arguments.of("/cosmo/event", "/info/events"),
                Arguments.of("/shop", "/info/goods"),
                Arguments.of("/activities/voting", "/info/voting"),
                Arguments.of("/add", "/schedule/new"),
                Arguments.of("/myposts", "/account/posts"),
                Arguments.of("/mypage", "/account"),
                Arguments.of("/triples/artist/12", "/about/members/12"),
                Arguments.of("/triples/artist/12/feeds", "/about/members/12/feeds"),
                Arguments.of("/triples/album/12", "/about/albums/12"),
                Arguments.of("/triples/unit/12", "/about/units/12"),
                Arguments.of("/cosmo/objekt/detail/slug", "/cosmo/objekts/slug"),
                Arguments.of("/cosmo/profile/Fan", "/cosmo/profiles/Fan"),
                Arguments.of("/media/signal/HwTZTz9j2e0", "/media/official/HwTZTz9j2e0"),
                Arguments.of("/cosmo/event/12", "/info/events/12"),
                Arguments.of("/shop/12", "/info/goods/12"),
                Arguments.of("/edit/12", "/schedule/12/edit"),
                Arguments.of("/article/free", "/cosmo/trade"),
                Arguments.of("/article/chat", "/cosmo/trade"),
                Arguments.of("/article/all", "/cosmo/trade"),
                Arguments.of("/article/group-orders", "/cosmo/trade"),
                Arguments.of("/article/group-orders/new", "/cosmo/trade"),
                Arguments.of("/article/group-orders/12", "/cosmo/trade"),
                Arguments.of("/article/group-orders/12/edit", "/cosmo/trade"),
                Arguments.of("/trade", "/cosmo/trade"),
                Arguments.of("/trade/new", "/cosmo/trade/new"),
                Arguments.of("/trade/12", "/cosmo/trade/12"),
                Arguments.of("/trade/12/edit", "/cosmo/trade/12/edit"),
                Arguments.of("/trade/objekt-options", "/cosmo/trade/objekt-options"),
                Arguments.of("/article/trade", "/cosmo/trade"),
                Arguments.of("/article/trade/new", "/cosmo/trade/new"),
                Arguments.of("/article/trade/12", "/cosmo/trade/12"),
                Arguments.of("/article/trade/12/edit", "/cosmo/trade/12/edit"),
                Arguments.of("/article/trade/objekt-options", "/cosmo/trade/objekt-options"),
                Arguments.of("/sell", "/cosmo/sell"),
                Arguments.of("/sell/new", "/cosmo/sell/new"),
                Arguments.of("/sell/12", "/cosmo/sell/12"),
                Arguments.of("/sell/12/edit", "/cosmo/sell/12/edit"),
                Arguments.of("/sell/objekt-options", "/cosmo/sell/objekt-options"),
                Arguments.of("/article/sell", "/cosmo/sell"),
                Arguments.of("/article/sell/new", "/cosmo/sell/new"),
                Arguments.of("/article/sell/12", "/cosmo/sell/12"),
                Arguments.of("/article/sell/12/edit", "/cosmo/sell/12/edit"),
                Arguments.of("/article/sell/objekt-options", "/cosmo/sell/objekt-options"),
                Arguments.of("/cosmo/objekt/detail/slug/download/front", "/cosmo/objekts/slug/download/front"),
                Arguments.of("/cosmo/objekt/detail/slug/issued", "/cosmo/objekts/slug/issued"),
                Arguments.of("/cosmo/objekt/detail/slug/lookup", "/cosmo/objekts/slug/lookup"),
                Arguments.of("/cosmo/objekt/detail/slug/owner", "/cosmo/objekts/slug/owner"),
                Arguments.of("/cosmo/objekt/detail/slug/transfers", "/cosmo/objekts/slug/transfers")
        );
    }

    @Test
    void movesNicknameIntoThePathAndPreservesQuery() throws Exception {
        for (String suffix : new String[]{"", "/more"}) {
            mvc.perform(get(URI.create("/cosmo/collection" + suffix + "?nickname=Fan%20Club&page=2")))
                    .andExpect(status().isMovedPermanently())
                    .andExpect(redirectedUrl("/cosmo/profiles/Fan%20Club/collection" + suffix + "?nickname=Fan%20Club&page=2"));
        }
    }

    @Test
    void preservesTheLegacyMemberFilter() throws Exception {
        mvc.perform(get(URI.create("/cosmo/objekt/member?name=HaYeon&q=Cream")))
                .andExpect(status().isMovedPermanently())
                .andExpect(redirectedUrl("/cosmo/objekts?group=members&member=HaYeon&name=HaYeon&q=Cream"));
    }

    @Test
    void neverRedirectsWrites() throws Exception {
        mvc.perform(post("/trade/new")).andExpect(status().isMethodNotAllowed());
    }
}
