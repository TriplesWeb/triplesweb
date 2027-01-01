package com.example.triplesweb.controller;

import com.example.triplesweb.config.MustacheConfig;
import com.example.triplesweb.entity.Article;
import com.example.triplesweb.entity.ArticleFile;
import com.example.triplesweb.entity.ArticleObjekt;
import com.example.triplesweb.entity.MediaType;
import com.example.triplesweb.entity.SavedMeta;
import com.example.triplesweb.service.*;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.LongStream;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasProperty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = ArticleController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({MustacheConfig.class, ArticleUploadPolicy.class})
class GroupOrdersControllerTest {
    private static final String ARTICLE_HTML = """
            <p class="temporary"><strong>보존할 본문</strong>
            <a href="javascript&colon;void(0)">링크 문구</a>
            <img src="/uploads/sample.jpg" onerror="void(0)"></p><script>void(0)</script>
            """;

    @Autowired MockMvc mvc;
    @MockitoBean ArticleService articles;
    @MockitoBean ArticleFileServiceImpl files;
    @MockitoBean DateTimeFormatService dates;
    @MockitoBean ArticleObjektService links;
    @MockitoBean ObjektService objekts;
    @MockitoBean ArtistSnapshotService artists;

    private Article article(String category) {
        Article a=new Article(); a.setId(5L); a.setTitle("글"); a.setContent("<p>내용</p>"); a.setCategory(category);
        return a;
    }

    @ParameterizedTest
    @ValueSource(strings = {"trade", "sell"})
    void storedArticleRendersSanitizedWithoutMutatingEntity(String category) throws Exception {
        Article stored = article(category);
        LocalDateTime createdAt = LocalDateTime.of(2026, 12, 20, 12, 30);
        stored.setFormattedCreatedAt(createdAt);
        stored.setFiles(List.of(ArticleFile.builder()
                .id(10L)
                .article(stored)
                .file(SavedMeta.builder().originalName("sample.jpg").savedName("images/sample.jpg")
                        .mediaType(MediaType.IMAGE).size(12L).build())
                .build()));
        stored.setContent(ARTICLE_HTML);
        when(dates.formatKst(createdAt)).thenReturn("2026-12-20 12:30");
        String path = "/cosmo/" + category;
        if (category.equals("trade")) {
            when(articles.findRecentByCategory("trade", 10)).thenReturn(List.of(stored));
        } else {
            ArticleObjekt have = new ArticleObjekt();
            have.setSide("HAVE");
            when(links.groupByArticleId(List.of(5L))).thenReturn(Map.of(5L, List.of(have)));
            when(articles.findCategoryBatchBefore("sell", "writer", "", Long.MAX_VALUE, 100))
                    .thenReturn(List.of(stored));
        }
        when(articles.showWithFiles(5L)).thenReturn(stored);

        var list = mvc.perform(get(path)).andExpect(status().isOk()).andReturn();
        assertSanitizedArticle(Jsoup.parse(list.getResponse().getContentAsString()).selectFirst(".market-feed-desc"));

        var edit = mvc.perform(get(path + "/5/edit"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("files", hasSize(1)))
                .andExpect(model().attribute("formattedDate", is("2026-12-20 12:30")))
                .andReturn();
        assertSanitizedArticle(Jsoup.parse(edit.getResponse().getContentAsString()).selectFirst("#content"));
        assertThat(edit.getModelAndView().getModel().get("article")).isNotSameAs(stored);
        assertThat(stored.getContent()).isEqualTo(ARTICLE_HTML);
        assertThat(stored.getFiles()).hasSize(1);
        mvc.perform(get(path + "/5")).andExpect(redirectedUrl(path));
    }

    @ParameterizedTest
    @ValueSource(strings = {"trade", "sell"})
    void savesOnlySanitizedArticleAndRendersSanitizedRejectedEdit(String category) throws Exception {
        Article stored = article(category);
        stored.setContent(ARTICLE_HTML);
        when(articles.showWithFiles(5L)).thenReturn(stored);
        when(articles.create(any())).thenReturn(stored);
        when(articles.updateWithFiles(eq(5L), anyString(), anyString(), any(), any(), any())).thenReturn(stored);
        String path = "/cosmo/" + category;

        mvc.perform(multipart(path + "/new")
                        .param("title", "새 글").param("content", ARTICLE_HTML)
                        .param("selectedObjektIds", "have-uuid")
                        .param("selectedHaveObjektIds", "have-uuid").param("selectedWantObjektIds", "want-uuid"))
                .andExpect(redirectedUrl(path));
        var draft = ArgumentCaptor.forClass(Article.class);
        verify(articles).create(draft.capture());
        assertSanitizedArticle(Jsoup.parseBodyFragment(draft.getValue().getContent()).body());

        mvc.perform(multipart(path + "/5/edit")
                        .param("title", "수정한 글").param("content", ARTICLE_HTML)
                        .param("selectedObjektIds", "have-uuid")
                        .param("selectedHaveObjektIds", "have-uuid").param("selectedWantObjektIds", "want-uuid"))
                .andExpect(redirectedUrl(path));
        var savedHtml = ArgumentCaptor.forClass(String.class);
        verify(articles).updateWithFiles(eq(5L), eq("수정한 글"), savedHtml.capture(), any(), any(), any());
        assertSanitizedArticle(Jsoup.parseBodyFragment(savedHtml.getValue()).body());

        var rejected = mvc.perform(multipart(path + "/5/edit")
                        .param("title", "거절된 수정").param("content", ARTICLE_HTML))
                .andExpect(status().isOk()).andExpect(view().name("article/article_edit")).andReturn();
        assertSanitizedArticle(Jsoup.parse(rejected.getResponse().getContentAsString()).selectFirst("#content"));
        verify(articles, times(1)).updateWithFiles(anyLong(), anyString(), anyString(), any(), any(), any());
        assertThat(stored.getContent()).isEqualTo(ARTICLE_HTML);
    }

    private void assertSanitizedArticle(Element container) {
        assertThat(container).isNotNull();
        assertThat(container.select("p > strong").text()).isEqualTo("보존할 본문");
        assertThat(container.select("p").text()).contains("링크 문구");
        assertThat(container.select("p > img").attr("src")).isEqualTo("/uploads/sample.jpg");
        assertThat(container.select("a, script, [onerror], p[class]")).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
            "trade,new,extra.svg,1,415,지원하지 않는 파일 형식",
            "sell,new,extra.mp4,104857601,413,영상 파일의 크기 한도",
            "trade,5/edit,extra.html,1,415,지원하지 않는 파일 형식",
            "sell,5/edit,extra.jpg,20971521,413,이미지 파일의 크기 한도"
    })
    void invalidFormUploadsKeepInputAndSaveNothing(
            String category, String action, String filename, long size, int statusCode, String message) throws Exception {
        boolean editing = action.endsWith("/edit");
        var original = article(category);
        if (editing) {
            original.setFiles(List.of(ArticleFile.builder()
                    .id(10L)
                    .article(original)
                    .file(SavedMeta.builder().originalName("existing.jpg").savedName("images/existing.jpg")
                            .mediaType(MediaType.IMAGE).size(12L).build())
                    .build()));
            when(articles.showWithFiles(5L)).thenReturn(original);
        }
        var bad = new MockMultipartFile("uploadFiles", filename, null, new byte[]{1}) {
            @Override public long getSize() { return size; }
        };
        var result = mvc.perform(multipart("/cosmo/" + category + "/" + action)
                        .file(new MockMultipartFile("uploadFiles", "valid.JPG", null, new byte[]{1}))
                        .file(bad).param("title", "입력한 제목").param("content", "<p>입력한 내용</p>"))
                .andExpect(status().is(statusCode))
                .andExpect(view().name(editing ? "article/article_edit" : "article/article_new"))
                .andExpect(content().string(containsString(message)))
                .andExpect(model().attribute(editing ? "article" : "articleForm", hasProperty("title", is("입력한 제목"))));
        if (editing) {
            result.andExpect(content().string(containsString("입력한 내용")))
                    .andExpect(model().attribute("files", hasSize(1)));
            verify(articles).showWithFiles(5L);
        } else {
            result.andExpect(content().string(not(containsString("입력한 내용"))));
        }
        verifyNoMoreInteractions(articles);
        verifyNoInteractions(files);
        assertThat(original.getTitle()).isEqualTo("글");
        assertThat(original.getContent()).isEqualTo("<p>내용</p>");
    }

    @ParameterizedTest
    @ValueSource(strings = {"trade", "sell"})
    void rejectedCreateDoesNotEchoSubmittedHtml(String category) throws Exception {
        String payload = "<script>alert('xss')</script><img src=x onerror=alert(1)>";
        var bad = new MockMultipartFile("uploadFiles", "bad.svg", null, new byte[]{1});
        mvc.perform(multipart("/cosmo/" + category + "/new")
                        .file(bad).param("title", "입력한 제목").param("content", payload))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(view().name("article/article_new"))
                .andExpect(model().attribute("articleForm", hasProperty("title", is("입력한 제목"))))
                .andExpect(content().string(not(containsString("<script>alert('xss')</script>"))))
                .andExpect(content().string(not(containsString("onerror=alert(1)"))));
        verifyNoInteractions(articles, files);
    }

    @Test void marketTabsKeepTradeAndSellWithoutGroupOrders() throws Exception {
        for (String category : List.of("trade", "sell")) {
            Article row = article(category);
            ArticleObjekt have = new ArticleObjekt();
            have.setSide("HAVE");
            have.setMemberName("윤서연");
            when(articles.findRecentByCategory(eq(category), anyInt())).thenReturn(List.of(row));
            when(articles.findCategoryBatchBefore(eq(category), any(), any(), anyLong(), anyInt()))
                .thenReturn(List.of(row));
            when(links.groupByArticleId(anyList())).thenReturn(Map.of(5L, List.of(have)));
            mvc.perform(get("/cosmo/" + category)).andExpect(status().isOk())
                .andExpect(content().string(containsString("href=\"/cosmo/trade?")))
                .andExpect(content().string(containsString("href=\"/cosmo/sell?")))
                .andExpect(content().string(not(containsString("href=\"/article/group-orders\""))))
                .andExpect(content().string(not(containsString("분철"))))
                .andExpect(content().string(containsString("href=\"/cosmo/" + category + "?")))
                .andExpect(content().string(containsString("aria-current=\"page\"")))
                .andExpect(content().string(not(containsString(">추천<"))))
                .andExpect(content().string(containsString("objektSide=have")))
                .andExpect(content().string(not(containsString("objektSide=all"))))
                .andExpect(content().string(not(containsString(">전체</a>"))));
            if ("trade".equals(category)) {
                mvc.perform(get("/cosmo/" + category)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("market-feed")))
                    .andExpect(content().string(containsString("market-feed-card")))
                    .andExpect(content().string(containsString("market-feed-badge is-wtt")))
                    .andExpect(content().string(containsString(">HAVE<")))
                    .andExpect(content().string(containsString(">WANT<")))
                    .andExpect(content().string(containsString(">Have</a>")))
                    .andExpect(content().string(containsString(">Want</a>")))
                    .andExpect(content().string(containsString("market-member-picker")))
                    .andExpect(content().string(containsString("새 교환")))
                    .andExpect(content().string(not(containsString("article-board-heading is-market"))))
                    .andExpect(content().string(not(containsString(">분류<"))))
                    .andExpect(content().string(containsString("market-season-toggle")))
                    .andExpect(content().string(containsString("market-class-toggle")))
                    .andExpect(content().string(containsString("id=\"market-season-label\" class=\"truncate\">전체<")))
                    .andExpect(content().string(containsString("id=\"market-class-label\" class=\"truncate\">전체<")))
                    .andExpect(content().string(containsString("objekt-filter.css")));
            } else {
                mvc.perform(get("/cosmo/" + category)).andExpect(status().isOk())
                    .andExpect(content().string(containsString("market-feed")))
                    .andExpect(content().string(containsString("market-feed-card")))
                    .andExpect(content().string(not(containsString("article-board-heading is-market"))))
                    .andExpect(content().string(not(containsString(">분류<"))))
                    .andExpect(content().string(containsString(">판매</a>")))
                    .andExpect(content().string(containsString(">구매</a>")))
                    .andExpect(content().string(containsString("objektSide=want")))
                    .andExpect(content().string(containsString("새 거래")))
                    .andExpect(content().string(not(containsString(">Have</a>"))))
                    .andExpect(content().string(not(containsString(">Want</a>"))));
            }
        }
        mvc.perform(get("/info")).andExpect(status().isNotFound());
        mvc.perform(get("/notice")).andExpect(status().isNotFound());
        mvc.perform(get("/article/info")).andExpect(status().isNotFound())
            .andExpect(content().string(not(containsString("class=\"market-tabs\""))));
    }

    @Test void memberSearchContinuesPastTwoHundredAndLegacyAllMatchesWant() throws Exception {
        List<Article> first = LongStream.iterate(300, n -> n - 1).limit(100).mapToObj(id -> {
            Article a = article("trade"); a.setId(id); return a;
        }).toList();
        List<Article> second = LongStream.iterate(200, n -> n - 1).limit(100).mapToObj(id -> {
            Article a = article("trade"); a.setId(id); return a;
        }).toList();
        Article older = article("trade");
        older.setId(100L);
        older.setTitle("오래된 교환 글");
        ArticleObjekt want = new ArticleObjekt();
        want.setSide("WANT");
        want.setMemberName("S1 X S9");
        when(articles.findCategoryBatchBefore(eq("trade"), eq("writer"), eq(""), anyLong(), eq(100)))
            .thenAnswer(inv -> {
                long before = inv.getArgument(3);
                if (before == Long.MAX_VALUE) return first;
                if (before == 201L) return second;
                if (before == 101L) return List.of(older);
                return List.of();
            });
        when(links.groupByArticleId(anyList())).thenAnswer(inv -> {
            List<Long> ids = inv.getArgument(0);
            return ids.contains(100L) ? Map.of(100L, List.of(want)) : Map.of();
        });

        mvc.perform(get("/cosmo/trade").param("member", "윤서연").param("objektSide", "all"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("오래된 교환 글")))
            .andExpect(content().string(containsString("Have와 Want 양쪽에서 선택한 멤버를 검색합니다")));
        mvc.perform(get("/cosmo/trade").param("member", "윤서연").param("objektSide", "have"))
            .andExpect(status().isOk())
            .andExpect(content().string(not(containsString("오래된 교환 글"))))
            .andExpect(content().string(containsString("market-member-picker is-filtered")))
            .andExpect(content().string(containsString("market-member-picker")));
        mvc.perform(get("/cosmo/trade").param("member", "윤서연").param("objektSide", "want"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("오래된 교환 글")));
        verify(articles, atLeastOnce()).findCategoryBatchBefore("trade", "writer", "", 101L, 100);
    }

    @Test void seasonAndClassFiltersKeepMatchingTradePosts() throws Exception {
        Article post = article("trade");
        post.setId(77L);
        post.setTitle("크림02 지 교환");
        ArticleObjekt have = new ArticleObjekt();
        have.setSide("HAVE");
        have.setMemberName("코토네");
        have.setSeason("Cream02");
        have.setObjektClass("Z");
        when(articles.findCategoryBatchBefore(eq("trade"), eq("writer"), eq(""), anyLong(), eq(100)))
            .thenReturn(List.of(post));
        when(links.groupByArticleId(anyList())).thenReturn(Map.of(77L, List.of(have)));
        when(objekts.findCollections("triples")).thenReturn(List.of(
            Map.of("season", "Cream02", "class", "Z", "member", "Kotone")));
        mvc.perform(get("/cosmo/trade").param("season", "Cream02").param("class", "Z").param("objektSide", "have"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("크림02 지 교환")))
            .andExpect(content().string(containsString("name=\"season\" value=\"Cream02\" class=\"season-checkbox\" checked")))
            .andExpect(content().string(containsString("name=\"class\" value=\"Z\" class=\"class-checkbox\" checked")))
            .andExpect(content().string(containsString("초기화")));
        mvc.perform(get("/cosmo/trade").param("season", "Ever01").param("objektSide", "have"))
            .andExpect(status().isOk())
            .andExpect(content().string(not(containsString("크림02 지 교환"))));
    }

    @Test void memberSearchFindsEveryLinkedHaveAndWantName() throws Exception {
        Article post = article("trade");
        post.setId(88L);
        post.setTitle("코토네 김나경 교환");
        ArticleObjekt haveKotone = new ArticleObjekt();
        haveKotone.setSide("HAVE");
        haveKotone.setMemberName("코토네");
        ArticleObjekt haveNakyoung = new ArticleObjekt();
        haveNakyoung.setSide("HAVE");
        haveNakyoung.setMemberName("NaKyoung");
        ArticleObjekt wantNakyoung = new ArticleObjekt();
        wantNakyoung.setSide("WANT");
        wantNakyoung.setMemberName("김나경");
        when(articles.findCategoryBatchBefore(eq("trade"), eq("writer"), eq(""), anyLong(), eq(100)))
            .thenReturn(List.of(post));
        when(links.groupByArticleId(anyList())).thenReturn(Map.of(88L, List.of(haveKotone, haveNakyoung)));
        mvc.perform(get("/cosmo/trade").param("member", "김나경").param("objektSide", "have"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("코토네 김나경 교환")));
        mvc.perform(get("/cosmo/trade").param("member", "코토네"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("코토네 김나경 교환")));

        when(links.groupByArticleId(anyList())).thenReturn(Map.of(88L, List.of(haveKotone, wantNakyoung)));
        mvc.perform(get("/cosmo/trade").param("member", "김나경").param("objektSide", "have"))
            .andExpect(status().isOk())
            .andExpect(content().string(not(containsString("코토네 김나경 교환"))));
        mvc.perform(get("/cosmo/trade").param("member", "김나경").param("objektSide", "want"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("코토네 김나경 교환")));
    }

    @Test void sellTabsFilterHaveAndWantListings() throws Exception {
        Article sellHave = article("sell");
        sellHave.setId(11L);
        sellHave.setTitle("코토네 팝니다");
        Article sellWant = article("sell");
        sellWant.setId(12L);
        sellWant.setTitle("김나경 구합니다");
        ArticleObjekt have = new ArticleObjekt();
        have.setSide("HAVE");
        have.setMemberName("코토네");
        ArticleObjekt want = new ArticleObjekt();
        want.setSide("WANT");
        want.setMemberName("김나경");
        when(articles.findCategoryBatchBefore(eq("sell"), eq("writer"), eq(""), anyLong(), eq(100)))
            .thenReturn(List.of(sellHave, sellWant));
        when(links.groupByArticleId(anyList())).thenReturn(Map.of(11L, List.of(have), 12L, List.of(want)));

        mvc.perform(get("/cosmo/sell"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("코토네 팝니다")))
            .andExpect(content().string(not(containsString("김나경 구합니다"))));
        mvc.perform(get("/cosmo/sell").param("objektSide", "want"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("김나경 구합니다")))
            .andExpect(content().string(not(containsString("코토네 팝니다"))));
        mvc.perform(get("/cosmo/sell").param("member", "김나경").param("objektSide", "have"))
            .andExpect(status().isOk())
            .andExpect(content().string(not(containsString("김나경 구합니다"))))
            .andExpect(content().string(not(containsString("코토네 팝니다"))));
        mvc.perform(get("/cosmo/sell").param("member", "김나경").param("objektSide", "want"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("김나경 구합니다")))
            .andExpect(content().string(containsString("/cosmo/sell/new?objektSide=want")));
        mvc.perform(get("/cosmo/sell"))
            .andExpect(content().string(containsString("/cosmo/sell/new?objektSide=have")));
    }

    @Test void sellMemberSearchFindsAnyObjektOnListingSide() throws Exception {
        Article sellHave = article("sell");
        sellHave.setId(21L);
        sellHave.setTitle("테스트");
        Article sellWant = article("sell");
        sellWant.setId(22L);
        sellWant.setTitle("나경 구합니다");
        ArticleObjekt haveSeoyeon = new ArticleObjekt();
        haveSeoyeon.setSide("HAVE");
        haveSeoyeon.setMemberName("윤서연");
        ArticleObjekt haveKotone = new ArticleObjekt();
        haveKotone.setSide("HAVE");
        haveKotone.setMemberName("코토네");
        ArticleObjekt haveHayeon = new ArticleObjekt();
        haveHayeon.setSide("HAVE");
        haveHayeon.setMemberName("정하연");
        ArticleObjekt wantNakyoung = new ArticleObjekt();
        wantNakyoung.setSide("WANT");
        wantNakyoung.setMemberName("김나경");
        ArticleObjekt wantKotone = new ArticleObjekt();
        wantKotone.setSide("WANT");
        wantKotone.setMemberName("코토네");
        when(articles.findCategoryBatchBefore(eq("sell"), eq("writer"), eq(""), anyLong(), eq(100)))
            .thenReturn(List.of(sellHave, sellWant));
        when(links.groupByArticleId(anyList())).thenReturn(Map.of(
            21L, List.of(haveSeoyeon, haveKotone, haveHayeon),
            22L, List.of(wantNakyoung, wantKotone)));

        mvc.perform(get("/cosmo/sell").param("member", "코토네"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("테스트")))
            .andExpect(content().string(not(containsString("나경 구합니다"))))
            .andExpect(content().string(not(containsString(">분류<"))));
        mvc.perform(get("/cosmo/sell").param("member", "정하연"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("테스트")));
        mvc.perform(get("/cosmo/sell").param("member", "김나경"))
            .andExpect(status().isOk())
            .andExpect(content().string(not(containsString("테스트"))))
            .andExpect(content().string(not(containsString("나경 구합니다"))));
        mvc.perform(get("/cosmo/sell").param("member", "코토네").param("objektSide", "want"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("나경 구합니다")))
            .andExpect(content().string(not(containsString("테스트"))));
        mvc.perform(get("/cosmo/sell").param("member", "김나경").param("objektSide", "want"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("나경 구합니다")))
            .andExpect(content().string(not(containsString("테스트"))));
    }

    @Test void sellCreateStoresWantForBuyListing() throws Exception {
        Article sell = new Article();
        sell.setId(9L);
        sell.setTitle("구매");
        sell.setContent("<p>내용</p>");
        sell.setCategory("sell");
        when(articles.create(any())).thenReturn(sell);
        mvc.perform(multipart("/cosmo/sell/new")
                .param("title", "구매")
                .param("content", "<p>내용</p>")
                .param("selectedObjektIds", "want-uuid")
                .param("sellListingSide", "want"))
            .andExpect(redirectedUrl("/cosmo/sell"));
        verify(links).attachSelected(any(Article.class), eq(List.of()), eq(List.of("want-uuid")));

        mvc.perform(multipart("/cosmo/sell/new")
                .param("title", "판매")
                .param("content", "<p>내용</p>")
                .param("selectedObjektIds", "have-uuid")
                .param("sellListingSide", "have"))
            .andExpect(redirectedUrl("/cosmo/sell"));
        verify(links).attachSelected(any(Article.class), eq(List.of("have-uuid")), eq(List.of()));
        mvc.perform(get("/cosmo/sell/new").param("objektSide", "want"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("name=\"sellListingSide\" id=\"sellListingSide\" value=\"want\"")))
            .andExpect(content().string(containsString("id=\"sellListingWantBtn\"")))
            .andExpect(content().string(containsString("id=\"objektSellPreview\"")))
            .andExpect(content().string(containsString("구매 오브젝트")));

        mvc.perform(multipart("/cosmo/sell/new")
                .param("title", "빈 거래")
                .param("content", "<p>내용</p>")
                .param("sellListingSide", "have"))
            .andExpect(status().isOk())
            .andExpect(model().attribute("errorMessage", "오브젝트를 1개 이상 선택해주세요."));
    }

    @Test void noticeBoardIsNotFound() throws Exception {
        mvc.perform(get("/article/notice")).andExpect(status().isNotFound());
    }

    @Test void tradeCreateRequiresHaveAndWantThenStoresBoth() throws Exception {
        Article trade = new Article();
        trade.setId(7L);
        trade.setTitle("교환");
        trade.setContent("<p>내용</p>");
        trade.setCategory("trade");
        when(articles.create(any())).thenReturn(trade);
        mvc.perform(multipart("/cosmo/trade/new")
                .param("title", "교환")
                .param("content", "<p>내용</p>")
                .param("selectedHaveObjektIds", "have-uuid")
                .param("selectedWantObjektIds", "want-uuid"))
            .andExpect(redirectedUrl("/cosmo/trade"));
        verify(links).attachSelected(any(Article.class), eq(List.of("have-uuid")), eq(List.of("want-uuid")));

        mvc.perform(multipart("/cosmo/trade/new")
                .param("title", "교환")
                .param("content", "<p>내용</p>")
                .param("selectedHaveObjektIds", "have-uuid"))
            .andExpect(status().isOk())
            .andExpect(model().attribute("errorMessage", "Want 오브젝트를 1개 이상 선택해주세요."));
        verify(articles, times(1)).create(any());

        // 마켓은 제목·본문 없이 Have/Want만으로 등록 가능
        mvc.perform(multipart("/cosmo/trade/new")
                .param("title", "")
                .param("content", "")
                .param("selectedHaveObjektIds", "have-uuid")
                .param("selectedWantObjektIds", "want-uuid"))
            .andExpect(redirectedUrl("/cosmo/trade"));
        verify(articles, times(2)).create(any());
    }

    @Test void tradeNewFormPutsPickerFirstWithoutAuthorField() throws Exception {
        mvc.perform(get("/cosmo/trade/new"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("Have / Want")))
            .andExpect(content().string(containsString("data-default-open=\"true\"")))
            .andExpect(content().string(containsString("교환 올리기")))
            .andExpect(content().string(containsString("market-feed-swap")))
            .andExpect(content().string(containsString("member-portrait-picker")))
            .andExpect(content().string(containsString("objekt-workspace")))
            .andExpect(content().string(containsString("종류")))
            .andExpect(content().string(containsString("정렬")))
            .andExpect(content().string(not(containsString("로그인 필요"))))
            .andExpect(content().string(not(containsString("name=\"userid\""))))
            .andExpect(content().string(not(containsString(">제목</"))))
            .andExpect(content().string(not(containsString("파일 선택"))))
            .andExpect(content().string(containsString("설명")));
    }
}
