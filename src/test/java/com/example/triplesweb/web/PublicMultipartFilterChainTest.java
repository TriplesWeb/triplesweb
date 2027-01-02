package com.example.triplesweb.web;

import com.example.triplesweb.service.AboutAdminAuth;
import com.example.triplesweb.service.ArticleFileService;
import com.example.triplesweb.service.ArticleService;
import com.example.triplesweb.service.ArticleServiceImpl;
import com.example.triplesweb.service.FileStorageService;
import com.example.triplesweb.entity.Article;
import com.example.triplesweb.entity.ArticleFile;
import com.example.triplesweb.entity.SavedMeta;
import com.example.triplesweb.repository.ArticleFileRepository;
import com.example.triplesweb.repository.ArticleRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jsoup.Jsoup;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockPart;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class PublicMultipartFilterChainTest {
    @Autowired MockMvc mvc;
    @Autowired AboutAdminAuth adminAuth;
    @Autowired SessionRepository<?> sessions;
    @Value("${server.servlet.session.cookie.name}") String sessionCookie;

    @Autowired ArticleService articles;
    @Autowired ArticleRepository articleRows;
    @Autowired ArticleFileRepository fileRows;
    @Autowired FileStorageService storage;
    @Autowired PlatformTransactionManager transactions;
    @org.junit.jupiter.api.io.TempDir static Path uploads;

    @DynamicPropertySource
    static void uploadRoot(DynamicPropertyRegistry properties) {
        properties.add("file.upload-dir", () -> uploads.toString());
    }

    @Test
    void defaultWriteQuotaCombinesPostHandlersAndLegacyRoutes() throws Exception {
        var paths = List.of("/cosmo/trade/new", "/article/sell/new", "/trade/new",
                "/sell/999999", "/article/trade/999999/delete", "/cosmo/sell/999999/edit");
        var types = List.of(MediaType.APPLICATION_FORM_URLENCODED, MediaType.TEXT_PLAIN, MediaType.APPLICATION_JSON);
        for (int i = 0; i < 60; i++) {
            var builder = post(paths.get(i % paths.size())).with(csrf())
                    .with(req -> { req.setRemoteAddr("198.51.100.60"); return req; })
                    .contentType(types.get(i % types.size()))
                    .header("X-Forwarded-For", "203.0.113." + (i + 1))
                    .header("X-HTTP-Method-Override", "GET")
                    .param("_method", "GET");
            mvc.perform(builder)
                    .andExpect(result -> assertThat(result.getResponse().getStatus()).isIn(200, 302, 404));
        }
        mvc.perform(get("/cosmo/trade").with(req -> { req.setRemoteAddr("198.51.100.60"); return req; }))
                .andExpect(status().isOk());
        mvc.perform(get("/cosmo/trade/new").with(req -> { req.setRemoteAddr("198.51.100.60"); return req; }))
                .andExpect(status().isOk());
        mvc.perform(post("/cosmo/trade/new").with(csrf())
                        .with(req -> { req.setRemoteAddr("198.51.100.60"); return req; })
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED))
                .andExpect(status().isTooManyRequests())
                .andExpect(result -> assertThat(Long.parseLong(result.getResponse().getHeader("Retry-After")))
                        .isBetween(1L, 600L))
                .andExpect(header().string("Cache-Control", "no-store"));
        checkAdminWrite(sessions);
    }

    private <S extends Session> void checkAdminWrite(SessionRepository<S> repository) throws Exception {
        S session = repository.createSession();
        session.setAttribute(AboutAdminAuth.SESSION_ADMIN, true);
        repository.save(session);
        try {
            mvc.perform(post("/cosmo/trade/new").with(csrf())
                            .cookie(new Cookie(sessionCookie, Base64.getEncoder().encodeToString(
                                    session.getId().getBytes(StandardCharsets.UTF_8))))
                            .with(req -> { req.setRemoteAddr("198.51.100.60"); return req; })
                            .contentType(MediaType.APPLICATION_FORM_URLENCODED))
                    .andExpect(status().isOk());
        } finally {
            repository.deleteById(session.getId());
        }
    }

    @Test
    void renderedFormsSaveWithCsrfAndLeaveStoredFilesAlone() throws Exception {
        String name = UUID.randomUUID() + ".jpg";
        Path original = makeFile("images/artist/" + name);
        String url = "/uploads/images/artist/" + name;
        String title = "한글+제목&테스트-" + UUID.randomUUID();
        String dataImage = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8+8/QDwAEhQGAhKmMIQ==";
        String content = "<p>한글 본문 1+1 &amp; 교환</p><img src='" + url + "'><img src='" + dataImage + "'>";
        var newForm = mvc.perform(get("/cosmo/sell/new")).andExpect(status().isOk()).andReturn();
        var create = Jsoup.parse(newForm.getResponse().getContentAsString()).selectFirst("#articleForm");
        assertThat(create.attr("enctype")).isEmpty();
        assertThat(create.selectFirst("[data-article-photo-upload]").attr("data-endpoint"))
                .isEqualTo("/api/cosmo/sell/files");
        assertThat(create.selectFirst("input[name=_csrf]")).isNotNull();
        Cookie owner = newForm.getResponse().getCookie("article_owner");
        mvc.perform(post(create.attr("action")).with(csrf()).cookie(owner)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("title", title).param("content", content)
                        .param("uploadedFiles", url).param("selectedObjektIds", "example"))
                .andExpect(redirectedUrl("/cosmo/sell"));
        long id = articleRows.findByCategoryOrderByDisplayIdDesc("sell").stream()
                .filter(a -> title.equals(a.getTitle())).findFirst().orElseThrow().getId();
        assertThat(articles.showWithFiles(id).getFiles()).isEmpty();
        String savedContent = articles.show(id).getContent();
        assertThat(savedContent).contains("한글 본문 1+1 &amp; 교환").doesNotContain(url, dataImage);

        ArticleFile old = attach(articles.show(id), url, name);
        var editForm = mvc.perform(get("/cosmo/sell/" + id + "/edit").cookie(owner)).andExpect(status().isOk()).andReturn();
        var edit = Jsoup.parse(editForm.getResponse().getContentAsString()).selectFirst("#editForm");
        assertThat(edit.attr("enctype")).isEmpty();
        assertThat(edit.selectFirst("input[name=_csrf]")).isNotNull();
        String updatedContent = "<p>수정 한글 A+B &amp; C</p><img src='" + url + "'><img src='" + dataImage + "'>";
        mvc.perform(post(edit.attr("action")).with(csrf()).cookie(owner).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("title", title + "-수정").param("content", updatedContent)
                        .param("deletedFiles", old.getId().toString()).param("selectedObjektIds", "example"))
                .andExpect(redirectedUrl("/cosmo/sell"));
        assertThat(articles.show(id).getTitle()).isEqualTo(title + "-수정");
        assertThat(articles.show(id).getContent()).contains("수정 한글 A+B &amp; C").doesNotContain(url, dataImage);
        assertThat(fileRows.existsById(old.getId())).isTrue();
        mvc.perform(post("/cosmo/sell/" + id + "/delete").with(csrf()).cookie(owner))
                .andExpect(redirectedUrl("/cosmo/sell"));
        assertThat(articles.show(id)).isNull();
        assertThat(fileRows.existsById(old.getId())).isFalse();
        assertThat(original).exists();
    }

    @Test
    void deletesOnlyUnreferencedStoredAttachmentsAfterCommit() throws Exception {
        SavedMeta ownedTrade = storage.saveWithMeta(
                new MockMultipartFile("file", "owned.jpg", "image/jpeg", new byte[]{1, 2, 3}), "trade");
        SavedMeta ownedSellVideo = storage.saveWithMeta(
                new MockMultipartFile("file", "clip.mp4", "video/mp4", new byte[]{4, 5, 6}), "sell");
        SavedMeta sharedByUrl = storage.saveWithMeta(
                new MockMultipartFile("file", "shared.jpg", "image/jpeg", new byte[]{7, 8, 9}), "sell");
        SavedMeta sharedBySavedName = storage.saveWithMeta(
                new MockMultipartFile("file", "named.pdf", "application/pdf", new byte[]{10, 11}), "trade");
        SavedMeta referencedInBody = storage.saveWithMeta(
                new MockMultipartFile("file", "body.jpg", "image/jpeg", new byte[]{12, 13}), "trade");
        SavedMeta referencedVariant = storage.saveWithMeta(
                new MockMultipartFile("file", "variant.jpg", "image/jpeg", new byte[]{14, 15}), "sell");
        SavedMeta protectedArtist = storage.saveWithMeta(
                new MockMultipartFile("file", "portrait.jpg", "image/jpeg", new byte[]{16, 17}), "artist");

        String legacyName = UUID.randomUUID() + ".jpg";
        Path legacyFile = makeFile("images/trade/" + legacyName);

        Path ownedTradeFile = storage.resolvePhysicalPath(ownedTrade.getUrl());
        Path ownedTradeSidecar = ownedTradeFile.resolveSibling(ownedTradeFile.getFileName() + ".orig");
        Path ownedSellFile = storage.resolvePhysicalPath(ownedSellVideo.getUrl());
        Path sharedUrlFile = storage.resolvePhysicalPath(sharedByUrl.getUrl());
        Path sharedNameFile = storage.resolvePhysicalPath(sharedBySavedName.getUrl());
        Path bodyFile = storage.resolvePhysicalPath(referencedInBody.getUrl());
        Path variantFile = storage.resolvePhysicalPath(referencedVariant.getUrl());
        Path protectedFile = storage.resolvePhysicalPath(protectedArtist.getUrl());

        var deleting = seed("");
        attach(deleting, ownedTrade);
        attach(deleting, ownedSellVideo);
        attach(deleting, sharedByUrl);
        attach(deleting, sharedBySavedName);
        attach(deleting, referencedInBody);
        attach(deleting, referencedVariant);
        attach(deleting, protectedArtist);
        attach(deleting, "/uploads/images/trade/" + legacyName, legacyName);

        attach(seed(""), sharedByUrl);
        attach(seed(""), "/uploads/other/placeholder.pdf", sharedBySavedName.getSavedName());
        seed("<img src='" + referencedInBody.getUrl().toUpperCase(java.util.Locale.ROOT) + "'>");
        String variantStem = referencedVariant.getSavedName()
                .substring(0, referencedVariant.getSavedName().lastIndexOf('.'));
        seed("<img src='/uploads/thumbs/images/sell/" + variantStem + ".card2-480.jpg'>");

        new TransactionTemplate(transactions).executeWithoutResult(tx -> {
            articles.delete(deleting.getId());
            assertThat(ownedTradeFile).exists();
            assertThat(ownedSellFile).exists();
            assertThat(legacyFile).exists();
            tx.setRollbackOnly();
        });
        assertThat(ownedTradeFile).exists();
        assertThat(ownedSellFile).exists();
        assertThat(legacyFile).exists();
        assertThat(articles.showWithFiles(deleting.getId()).getFiles()).hasSize(8);

        AtomicBoolean cleanupRanWithoutOuterTransaction = new AtomicBoolean(false);
        var checkingService = new ArticleServiceImpl(articleRows, new ArticleFileService(articleRows, fileRows, storage, transactions) {
            @Override
            public void deleteUnreferenced(List<String> urls) {
                cleanupRanWithoutOuterTransaction.set(
                        !TransactionSynchronizationManager.isActualTransactionActive()
                                && TransactionSynchronizationManager.getResourceMap().isEmpty());
                super.deleteUnreferenced(urls);
            }
        }, transactions);
        checkingService.delete(deleting.getId());

        assertThat(articles.show(deleting.getId())).isNull();
        assertThat(ownedTradeFile).doesNotExist();
        assertThat(ownedTradeSidecar).doesNotExist();
        assertThat(ownedSellFile).doesNotExist();
        assertThat(legacyFile).doesNotExist();
        assertThat(sharedUrlFile).exists();
        assertThat(sharedNameFile).exists();
        assertThat(bodyFile).exists();
        assertThat(variantFile).exists();
        assertThat(protectedFile).exists();
        assertThat(cleanupRanWithoutOuterTransaction).isTrue();
    }

    @Test
    void postCommitCleanupFailureDoesNotAffectCommittedDelete() throws Exception {
        SavedMeta stored = storage.saveWithMeta(
                new MockMultipartFile("file", "err.jpg", "image/jpeg", new byte[]{1, 2}), "trade");
        Path physical = storage.resolvePhysicalPath(stored.getUrl());
        var deleting = seed("");
        attach(deleting, stored);

        var failingCleanup = new ArticleServiceImpl(articleRows, new ArticleFileService(articleRows, fileRows, storage, transactions) {
            @Override
            public void deleteUnreferenced(List<String> urls) {
                throw new IllegalStateException("Simulated cleanup failure");
            }
        }, transactions);

        assertThat(failingCleanup.delete(deleting.getId())).isNotNull();
        assertThat(articles.show(deleting.getId())).isNull();
        assertThat(physical).exists();
    }

    @Test
    void keepsFilesWhenStoredPathsAreNotCanonical() throws Exception {
        String name = UUID.randomUUID() + ".jpg";
        var original = makeFile("images/trade/2026-12-26/" + name);
        var deleting = seed("");
        for (String path : List.of("/uploads/images/trade/../trade/2026-12-26/",
                "/uploads/images%2ftrade/2026-12-26/",
                "/uploads/images/TRADE/2026-12-26/",
                "/uploads/images\\trade/2026-12-26/",
                "/uploads/images/trade/2026-12-26/nested/")) {
            attach(deleting, path + name, name);
        }
        articles.delete(deleting.getId());
        assertThat(original).exists();
        assertThat(articles.show(deleting.getId())).isNull();
    }

    @Test
    void keepsTargetWhenDateDirectoryIsSymbolicLink() throws Exception {
        String name = UUID.randomUUID() + ".jpg";
        Path outside = makeFile("images/artist/" + name);
        Path linkDir = uploads.resolve("images/trade/2026-12-27");
        Files.createDirectories(linkDir.getParent());
        try {
            Files.createSymbolicLink(linkDir, outside.getParent());
        } catch (IOException | UnsupportedOperationException ignored) {
            return;
        }
        var deleting = seed("");
        attach(deleting, "/uploads/images/trade/2026-12-27/" + name, name);
        articles.delete(deleting.getId());
        assertThat(outside).exists();
        assertThat(articles.show(deleting.getId())).isNull();
    }

    private Article seed(String content) {
        var article = new Article();
        article.setTitle("Attachment");
        article.setCategory("trade");
        article.setUserId("test");
        article.setContent(content);
        return articles.create(article);
    }

    private ArticleFile attach(Article article, SavedMeta meta) {
        return fileRows.save(ArticleFile.builder().article(article).file(SavedMeta.builder()
                .url(meta.getUrl()).savedName(meta.getSavedName()).originalName(meta.getOriginalName())
                .size(meta.getSize()).fileType(meta.getFileType()).mediaType(meta.getMediaType()).build()).build());
    }

    private ArticleFile attach(Article article, String url, String name) {
        return fileRows.save(ArticleFile.builder().article(article).file(SavedMeta.builder()
                .url(url).savedName(name).originalName(name).size(1).fileType("image/jpeg")
                .mediaType(com.example.triplesweb.entity.MediaType.IMAGE).build()).build());
    }

    private Path makeFile(String relative) throws IOException {
        Path path = uploads.resolve(relative);
        Files.createDirectories(path.getParent());
        return Files.write(path, new byte[]{1});
    }

    @Test
    void rejectsMultipartBeforeCsrf() throws Exception {
        mvc.perform(post("/cosmo/trade/new").contentType("multipart/form-data").content(new byte[9]))
                .andExpect(status().isForbidden())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().string(containsString("파일 업로드는 관리자만 할 수 있습니다.")));
    }

    @Test
    void anonymousPhotoRoutesRequireCsrfAndAcceptExactlyOneFile() throws Exception {
        var jpegOutput = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(2, 2, java.awt.image.BufferedImage.TYPE_INT_RGB),
                "JPEG", jpegOutput);
        byte[] jpegBytes = jpegOutput.toByteArray();
        var photo = new org.springframework.mock.web.MockPart("file", "image.jpg", jpegBytes);
        for (String path : List.of("/api/cosmo/trade/files", "/api/cosmo/sell/files")) {
            var builder = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart(path)
                    .part(photo).content(jpegBytes);
            mvc.perform(builder).andExpect(status().isForbidden());
            mvc.perform(builder.with(csrf()))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(jsonPath("$.url").value(org.hamcrest.Matchers.matchesPattern(
                            "/uploads/images/article-public/[0-9]{4}-[0-9]{2}-[0-9]{2}/[0-9a-f]{32}[.]jpg")));
            mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart(path)
                            .part(photo, new org.springframework.mock.web.MockPart("extra", new byte[]{1}))
                            .content(jpegBytes).with(csrf()))
                    .andExpect(status().isBadRequest()).andExpect(header().string("Cache-Control", "no-store"));
        }
        var pngOutput = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(2, 2, java.awt.image.BufferedImage.TYPE_INT_RGB),
                "PNG", pngOutput);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/api/cosmo/trade/files")
                        .part(new org.springframework.mock.web.MockPart("file", "image.png", pngOutput.toByteArray()))
                        .content(pngOutput.toByteArray()).with(csrf()))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().string("읽을 수 있는 사진을 선택해 주세요."));
        mvc.perform(post("/api/cosmo/trade/files").contentType("multipart/form-data; boundary=x"))
                .andExpect(status().isLengthRequired());
        mvc.perform(post("/api/cosmo/trade/files")
                        .contentType("multipart/form-data; boundary=x")
                        .header("Content-Length", "10")
                        .header("Transfer-Encoding", "chunked")
                        .content("0123456789"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/cosmo/trade/files/").contentType("multipart/form-data; boundary=x").content("x"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/cosmo/trade/new")
                        .header("X-Forwarded-Prefix", "/api/cosmo/trade/files")
                        .contentType("multipart/form-data; boundary=x").content("x"))
                .andExpect(status().isForbidden());
    }

    @Test
    void uploadedPublicPhotoSurvivesSaveAndRendersInListAndEditWithLegacyImage() throws Exception {
        var jpegOutput = new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(4, 4, java.awt.image.BufferedImage.TYPE_INT_RGB),
                "JPEG", jpegOutput);
        byte[] jpegBytes = jpegOutput.toByteArray();
        var uploadResult = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .multipart("/api/cosmo/trade/files")
                        .part(new org.springframework.mock.web.MockPart("file", "photo.jpg", jpegBytes))
                        .content(jpegBytes).with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        String body = uploadResult.getResponse().getContentAsString();
        String photoUrl = body.replaceAll(".*\"url\"\\s*:\\s*\"([^\"]+)\".*", "$1");
        String legacyUrl = "/uploads/images/trade/legacy-existing.jpg";
        String marker = "photo-check-" + UUID.randomUUID();

        var created = mvc.perform(post("/cosmo/trade/new").with(csrf())
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("title", marker)
                        .param("content", "<p>" + marker + "</p><img src='" + photoUrl + "' alt='첨부 사진'><img src='" + legacyUrl + "'>")
                        .param("selectedHaveObjektIds", "have-example")
                        .param("selectedWantObjektIds", "want-example"))
                .andExpect(redirectedUrl("/cosmo/trade")).andReturn();
        Cookie owner = created.getResponse().getCookie("article_owner");

        long id = articleRows.findByCategoryOrderByDisplayIdDesc("trade").stream()
                .filter(a -> a.getContent() != null && a.getContent().contains(marker))
                .findFirst().orElseThrow().getId();

        var listPage = mvc.perform(get("/cosmo/trade").param("limit", "100")).andExpect(status().isOk()).andReturn();
        var listDoc = Jsoup.parse(listPage.getResponse().getContentAsString());
        assertThat(listDoc.select(".market-feed-desc.detail-content img[src='" + photoUrl + "']")).isNotEmpty();

        var editPage = mvc.perform(get("/cosmo/trade/" + id + "/edit").cookie(owner)).andExpect(status().isOk()).andReturn();
        String editHtml = editPage.getResponse().getContentAsString();
        var editDoc = Jsoup.parse(editHtml);
        assertThat(editDoc.select("#content img[src='" + photoUrl + "']")).isNotEmpty();
        assertThat(editDoc.select("#content img[src='" + legacyUrl + "']")).isEmpty();
        assertThat(editDoc.select("script[src*='/js/article-photo-upload.js?v=']")).isNotEmpty();

        var newPage = mvc.perform(get("/cosmo/trade/new")).andExpect(status().isOk()).andReturn();
        assertThat(Jsoup.parse(newPage.getResponse().getContentAsString())
                .select("script[src*='/js/article-photo-upload.js?v=']")).isNotEmpty();
    }

    @Test
    void adminVideoUploadAndExactMediaDeletion() throws Exception {
        checkAdminVideo(sessions);
    }

    private <S extends Session> void checkAdminVideo(SessionRepository<S> repository) throws Exception {
        S session = repository.createSession();
        session.setAttribute(AboutAdminAuth.SESSION_ADMIN, true);
        repository.save(session);
        Cookie admin = new Cookie(sessionCookie, Base64.getEncoder().encodeToString(
                session.getId().getBytes(StandardCharsets.UTF_8)));
        String endpoint = "/api/cosmo/trade/videos";
        byte[] bytes = new byte[]{0, 0, 0, 12, 'f', 't', 'y', 'p', 'i', 's', 'o', 'm'};
        var valid = new MockPart("file", "clip.m4v", bytes);
        var invalid = new MockPart("file", "clip.mp4", new byte[]{1, 2, 3});
        try {
            mvc.perform(post(endpoint)).andExpect(status().isForbidden());
            mvc.perform(multipart(endpoint)
                            .part(valid).with(csrf())).andExpect(status().isForbidden());
            mvc.perform(multipart(endpoint)
                            .part(invalid).cookie(admin).with(csrf())).andExpect(status().isUnsupportedMediaType());
            var upload = mvc.perform(multipart(endpoint)
                            .part(valid).cookie(admin).with(csrf())).andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", "no-store")).andReturn();
            String video = new ObjectMapper().readTree(
                    upload.getResponse().getContentAsString()).get("url").asText();
            assertThat(video).matches("/uploads/videos/article-admin/[0-9-]+/[a-f0-9]{32}[.]m4v");
            mvc.perform(get(video).header("Range", "bytes=0-3"))
                    .andExpect(status().isPartialContent()).andExpect(content().contentTypeCompatibleWith("video/mp4"));

            String markup = "<video controls><source src='" + video + "' type='video/mp4'></video>";
            Article first = seed(markup + "<p>설명</p>");
            Article second = seed(markup);
            String delete = "/cosmo/trade/" + first.getId() + "/media/delete";
            mvc.perform(post(delete).param("src", video).with(csrf())).andExpect(status().isForbidden());
            mvc.perform(post(delete).param("src", video + "?different").with(csrf()).cookie(admin))
                    .andExpect(status().isNotFound());
            mvc.perform(post(delete).param("src", video).with(csrf()).cookie(admin))
                    .andExpect(status().isNoContent());
            assertThat(articles.show(first.getId()).getContent()).isEqualTo("<p>설명</p>");
            Path file = storage.resolvePhysicalPath(video);
            assertThat(file).exists();
            var transaction = new TransactionTemplate(transactions);
            transaction.executeWithoutResult(status -> {
                articles.update(second.getId(), "수정", "<p>임시로 바꾼 글</p>");
                status.setRollbackOnly();
            });
            assertThat(file).exists();
            assertThat(articles.show(second.getId()).getContent()).contains(video);

            AtomicBoolean updateCleanupWithoutTx = new AtomicBoolean(false);
            AtomicBoolean removeCleanupWithoutTx = new AtomicBoolean(false);
            var checkingService = new ArticleServiceImpl(articleRows, new ArticleFileService(articleRows, fileRows, storage, transactions) {
                @Override
                public void deleteUnreferenced(List<String> urls) {
                    boolean released = !TransactionSynchronizationManager.isActualTransactionActive()
                            && TransactionSynchronizationManager.getResourceMap().isEmpty();
                    if (urls.contains(video)) updateCleanupWithoutTx.set(released);
                    super.deleteUnreferenced(urls);
                }
            }, transactions);
            assertThatThrownBy(() -> checkingService.update(second.getId(), "실패 수정", "<p>롤백</p>", saved -> {
                throw new IllegalStateException("objekt sync failed");
            })).isInstanceOf(IllegalStateException.class);
            assertThat(file).exists();
            assertThat(articles.show(second.getId()).getContent()).contains(video);
            checkingService.update(second.getId(), "수정", "<p>영상 제거</p>", saved -> {});
            assertThat(updateCleanupWithoutTx).isTrue();
            assertThat(file).doesNotExist();

            var secondUpload = mvc.perform(multipart(endpoint)
                            .part(valid).cookie(admin).with(csrf())).andExpect(status().isOk()).andReturn();
            String secondVideo = new ObjectMapper().readTree(
                    secondUpload.getResponse().getContentAsString()).get("url").asText();
            Path secondFile = storage.resolvePhysicalPath(secondVideo);
            Article third = seed("<video controls><source src='" + secondVideo + "' type='video/mp4'></video><p>남김</p>");
            var removeCheckingService = new ArticleServiceImpl(articleRows, new ArticleFileService(articleRows, fileRows, storage, transactions) {
                @Override
                public void deleteUnreferenced(List<String> urls) {
                    removeCleanupWithoutTx.set(!TransactionSynchronizationManager.isActualTransactionActive()
                            && TransactionSynchronizationManager.getResourceMap().isEmpty());
                    super.deleteUnreferenced(urls);
                }
            }, transactions);
            assertThat(removeCheckingService.removeMedia(third.getId(), "trade", secondVideo)).isTrue();
            assertThat(removeCleanupWithoutTx).isTrue();
            assertThat(secondFile).doesNotExist();
        } finally {
            repository.deleteById(session.getId());
        }
    }

    @Test
    void adminLoginRotatesSpringSessionAndKeepsAdminAuthenticated() throws Exception {
        checkAdminSessionRotation(sessions);
    }

    private <S extends Session> void checkAdminSessionRotation(SessionRepository<S> repository) throws Exception {
        Object previousPassword = ReflectionTestUtils.getField(adminAuth, "adminPassword");
        ReflectionTestUtils.setField(adminAuth, "adminPassword", "rotation-secret");
        S existing = repository.createSession();
        existing.setAttribute("marker", "kept");
        repository.save(existing);
        String oldEncoded = Base64.getEncoder().encodeToString(existing.getId().getBytes(StandardCharsets.UTF_8));
        Cookie oldCookie = new Cookie(sessionCookie, oldEncoded);
        String rotatedId = null;
        try {
            var login = mvc.perform(post("/api/about/members/admin/login")
                            .cookie(oldCookie).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"password\":\"rotation-secret\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.admin").value(true))
                    .andReturn();
            Cookie rotatedCookie = login.getResponse().getCookie(sessionCookie);
            assertThat(rotatedCookie).isNotNull();
            assertThat(rotatedCookie.getValue()).isNotEqualTo(oldEncoded);
            rotatedId = new String(Base64.getDecoder().decode(rotatedCookie.getValue()), StandardCharsets.UTF_8);

            mvc.perform(get("/api/about/members/admin/status").cookie(rotatedCookie))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.admin").value(true));
            mvc.perform(get("/api/about/members/admin/status").cookie(oldCookie))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.admin").value(false));
            mvc.perform(post("/api/about/members/admin/logout").cookie(rotatedCookie).with(csrf()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.admin").value(false));
            mvc.perform(get("/api/about/members/admin/status").cookie(rotatedCookie))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.admin").value(false));
        } finally {
            ReflectionTestUtils.setField(adminAuth, "adminPassword", previousPassword);
            repository.deleteById(existing.getId());
            if (rotatedId != null) repository.deleteById(rotatedId);
        }
    }

    @Test
    void removedLegacyUploadRemainsUnavailableToAdminsAndVisitors() throws Exception {
        verifyAdminSession(sessions);
    }

    private <S extends Session> void verifyAdminSession(SessionRepository<S> repository) throws Exception {
        S session = repository.createSession();
        session.setAttribute(AboutAdminAuth.SESSION_ADMIN, true);
        repository.save(session);
        String id = Base64.getEncoder().encodeToString(session.getId().getBytes(StandardCharsets.UTF_8));
        try {
            String path = "/api/article/sell/uploadFile";
            mvc.perform(post(path).with(csrf()).cookie(new Cookie(sessionCookie, id)).contentType("multipart/form-data"))
                    .andExpect(status().isNotFound());
            mvc.perform(post(path).with(csrf()).contentType("multipart/form-data"))
                    .andExpect(status().isForbidden());
        } finally {
            repository.deleteById(session.getId());
        }
    }

    @Test
    void deletingArticleRemovesOnlyPublicPhotosWithNoOtherReference() throws Exception {
        String relative = "images/article-public/2026-12-29/";
        String unused = relative + "2".repeat(32) + ".jpg";
        String shared = relative + "3".repeat(32) + ".jpg";
        var unusedFile = makeFile(unused);
        var sharedFile = makeFile(shared);
        var deleting = seed("<img src='/uploads/" + unused + "'><img src='/uploads/" + shared + "'>");
        seed("<img src='/uploads/" + shared + "'>");
        articles.delete(deleting.getId());
        assertThat(unusedFile).doesNotExist();
        assertThat(sharedFile).exists();
    }
}
