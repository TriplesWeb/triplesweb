package com.example.triplesweb.config;

import com.example.triplesweb.service.MediaService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.doThrow;

class StartupWarmupTest {
    @Test
    void warmsMediaCatalogAndRequestsConfiguredPathsInOrderEvenWhenSomeFail() throws Exception {
        var seen = new CopyOnWriteArrayList<String>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            seen.add(exchange.getRequestURI().toString());
            int status = exchange.getRequestURI().getPath().equals("/broken") ? 500 : 200;
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        });
        server.start();
        try {
            MediaService media = mock(MediaService.class);
            var warmup = new StartupWarmup(media, true, List.of("/", "/broken", "/media/official?tab=mv", "no-slash"), 0);

            warmup.run(server.getAddress().getPort());

            verify(media).warmCatalog();
            assertThat(seen).containsExactly("/", "/broken", "/media/official?tab=mv");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void aFailingCatalogWarmupDoesNotStopTheScreenRequests() throws Exception {
        var seen = new CopyOnWriteArrayList<String>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            seen.add(exchange.getRequestURI().toString());
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        try {
            MediaService media = mock(MediaService.class);
            doThrow(new IllegalStateException("db down")).when(media).warmCatalog();

            new StartupWarmup(media, true, List.of("/media/official"), 0).run(server.getAddress().getPort());

            assertThat(seen).containsExactly("/media/official");
        } finally {
            server.stop(0);
        }
    }
}
