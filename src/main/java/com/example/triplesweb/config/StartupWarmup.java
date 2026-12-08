package com.example.triplesweb.config;

import com.example.triplesweb.service.MediaService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.context.WebServerInitializedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

/**
 * 앱이 뜬 직후 첫 방문자가 느린 응답을 받지 않도록 주요 캐시와 화면을 미리 한 번 돌려 둔다.
 *
 * <p>캐시 채우기(미디어 카탈로그)와 대표 화면 요청(템플릿 컴파일, JIT, 화면별 캐시)을 낮은 우선순위의
 * 백그라운드 스레드에서 한 번에 하나씩, 요청 사이에 간격을 두고 실행한다. 실패는 무시한다.
 * 웹 서버가 없는 테스트 컨텍스트에서는 아무것도 하지 않는다.
 */
@Component
public class StartupWarmup {
    private static final Logger log = LoggerFactory.getLogger(StartupWarmup.class);

    private final MediaService media;
    private final boolean enabled;
    private final List<String> paths;
    private final long gapMillis;
    private volatile boolean started;

    public StartupWarmup(
            MediaService media,
            @Value("${warmup.enabled:true}") boolean enabled,
            @Value("${warmup.paths:/,/media/official,/media/official?tab=mv,/media/official?partial=1,/api/media/official/pick-catalog?includeShorts=true,/search?keyword=tripleS,/about/members,/cosmo/objekts,"
                    + "/cosmo/trade,/cosmo/sell,/media/archive,/media/archive/all,/schedule,/info/events,/info/goods}") List<String> paths,
            @Value("${warmup.gap-ms:300}") long gapMillis) {
        this.media = media;
        this.enabled = enabled;
        this.paths = paths;
        this.gapMillis = gapMillis;
    }

    @EventListener
    public void onWebServerReady(WebServerInitializedEvent event) {
        // 관리 포트 컨텍스트가 따로 있어도 서비스 포트에서만 한 번 시작한다.
        if (!enabled || started || "management".equals(event.getApplicationContext().getServerNamespace())) return;
        started = true;
        int port = event.getWebServer().getPort();
        Thread worker = new Thread(() -> run(port), "startup-warmup");
        worker.setDaemon(true);
        worker.setPriority(Thread.MIN_PRIORITY);
        worker.start();
    }

    void run(int port) {
        long begin = System.nanoTime();
        try {
            Thread.sleep(1_500);
            warmMediaCatalog();
            // 세션을 만드는 화면이 있어도 예열이 세션을 요청마다 새로 만들지 않도록 쿠키를 한 세션으로 유지한다.
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
                    .cookieHandler(new java.net.CookieManager()).build();
            for (String path : paths) {
                String trimmed = path == null ? "" : path.trim();
                if (!trimmed.startsWith("/")) continue;
                get(client, port, trimmed);
                Thread.sleep(gapMillis);
            }
            log.info("시작 예열 완료: {}개 화면, {}ms", paths.size(), (System.nanoTime() - begin) / 1_000_000);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException ex) {
            log.warn("시작 예열 중단", ex);
        }
    }

    private void warmMediaCatalog() {
        try {
            media.warmCatalog();
        } catch (RuntimeException ex) {
            log.warn("미디어 카탈로그 예열 실패", ex);
        }
    }

    private static void get(HttpClient client, int port, String path) throws InterruptedException {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                    .timeout(Duration.ofSeconds(30))
                    .header("Accept-Encoding", "identity")
                    .header("User-Agent", "triplesweb-startup-warmup")
                    .GET().build();
            client.send(request, HttpResponse.BodyHandlers.discarding());
        } catch (java.io.IOException | RuntimeException ex) {
            log.debug("예열 요청 실패 {}: {}", path, ex.toString());
        }
    }
}
