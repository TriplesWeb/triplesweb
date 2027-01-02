package com.example.triplesweb.service;

import com.example.triplesweb.repository.ArticleFileRepository;
import com.example.triplesweb.repository.ArticleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class ArticleFileService {
    private static final Pattern ATTACHMENT_PATH = Pattern.compile(
            "/uploads/(images|videos|files)/(trade|sell)/(?:[0-9]{4}-[0-9]{2}-[0-9]{2}/)?[a-zA-Z0-9_-]+(?:[.][a-zA-Z0-9_-]+)*");

    private final ArticleRepository articles;
    private final ArticleFileRepository files;
    private final FileStorageService storage;
    private final PlatformTransactionManager transactionManager;

    static boolean isLegacyAttachmentPath(String url) {
        return url != null && ATTACHMENT_PATH.matcher(url).matches();
    }

    static String fileStem(String url) {
        int slash = url.lastIndexOf('/');
        String name = slash >= 0 ? url.substring(slash + 1) : url;
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    public void deleteUnreferenced(List<String> urls) {
        if (urls == null || urls.isEmpty()) return;
        Set<String> candidates = new LinkedHashSet<>();
        urls.stream().filter(ArticleFileService::isManagedPath)
                .forEach(candidates::add);
        if (candidates.isEmpty()) return;

        for (String url : candidates) {
            try {
                String stem = fileStem(url);
                if (stem.isBlank() || isReferenced(stem)) {
                    continue;
                }
                if (isSafePhysicalAttachment(url)) {
                    storage.deleteFile(url);
                }
            } catch (IOException | RuntimeException ex) {
                log.warn("게시글 첨부 파일 삭제 실패: {}", url, ex);
            }
        }
    }

    static boolean isManagedPath(String url) {
        return isLegacyAttachmentPath(url) || PublicArticlePhotos.isPhotoPath(url)
                || SocialMediaUploadFiles.isArticleVideoUrl(url);
    }

    boolean photoExists(String url) {
        try {
            return PublicArticlePhotos.isPhotoPath(url) && isSafePhysicalAttachment(url);
        } catch (IOException | RuntimeException ex) {
            return false;
        }
    }

    void deleteCheckedPhotos(List<String> urls) throws IOException {
        for (String url : urls) {
            if (PublicArticlePhotos.isPhotoPath(url) && isSafePhysicalAttachment(url)) {
                storage.deleteFile(url);
            }
        }
    }

    boolean isReferenced(String stem) {
        if (TransactionSynchronizationManager.isActualTransactionActive() && transactionManager != null) {
            var tx = new TransactionTemplate(transactionManager);
            tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            tx.setReadOnly(true);
            return !Boolean.FALSE.equals(tx.execute(status -> queryReferenced(stem)));
        }
        return queryReferenced(stem);
    }

    private boolean queryReferenced(String stem) {
        return files.existsByFileUrlContainingIgnoreCaseOrFileSavedNameContainingIgnoreCase(stem, stem)
                || articles.existsByContentContainingIgnoreCase(stem);
    }

    private boolean isSafePhysicalAttachment(String url) throws IOException {
        Path target = storage.resolvePhysicalPath(url);
        Path relative = Path.of(storage.toRelativePath(url));
        int depth = relative.getNameCount();
        if (depth != 3 && depth != 4) {
            return false;
        }
        Path root = target;
        for (int i = 0; i < depth; i++) {
            root = root.getParent();
            if (root == null) return false;
        }
        if (!Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
            return false;
        }
        Path current = root;
        for (Path segment : relative) {
            current = current.resolve(segment);
            if (Files.isSymbolicLink(current)) {
                return false;
            }
        }
        Path realRoot = root.toRealPath();
        return target.toRealPath().equals(realRoot.resolve(relative));
    }
}
