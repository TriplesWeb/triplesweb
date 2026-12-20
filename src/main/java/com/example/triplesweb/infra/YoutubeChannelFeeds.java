package com.example.triplesweb.infra;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Public Atom feeds. An empty result for a channel requests the uploads-playlist fallback. */
final class YoutubeChannelFeeds {
    static final int MAX_BYTES = 512_000;
    static final int MAX_IDS = 50;
    private static final Duration TIMEOUT = Duration.ofSeconds(4);
    private static final String ATOM = "http://www.w3.org/2005/Atom";
    private static final String YOUTUBE = "http://www.youtube.com/xml/schemas/2015";
    private static final String FEED_HOST = "www.youtube.com";
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    Map<String, List<String>> latest(Set<String> channels) {
        Map<String, CompletableFuture<List<String>>> requests = new LinkedHashMap<>();
        for (String channel : channels) {
            if (channel == null || !channel.matches("UC[A-Za-z0-9_-]{22}")) continue;
            HttpRequest request = HttpRequest.newBuilder(
                            URI.create("https://www.youtube.com/feeds/videos.xml?channel_id=" + channel))
                    .timeout(TIMEOUT).GET().build();
            CompletableFuture<HttpResponse<byte[]>> response = http.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray());
            requests.put(channel, response.orTimeout(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS)
                    .handle((result, error) -> {
                        if (error != null) {
                            response.cancel(true);
                            return List.of();
                        }
                        return feedIds(result);
                    }));
        }
        Map<String, List<String>> feeds = new LinkedHashMap<>();
        requests.forEach((channel, request) -> feeds.put(channel, request.join()));
        return feeds;
    }

    private static List<String> feedIds(HttpResponse<byte[]> result) {
        if (result == null || result.statusCode() != 200 || result.body() == null) return List.of();
        URI uri = result.uri();
        if (uri == null || uri.getHost() == null || !FEED_HOST.equalsIgnoreCase(uri.getHost())) return List.of();
        if (result.body().length == 0 || result.body().length > MAX_BYTES) return List.of();
        return videoIds(new String(result.body(), StandardCharsets.UTF_8));
    }

    static List<String> videoIds(String xml) {
        if (xml == null || xml.isBlank() || xml.length() > MAX_BYTES) return List.of();
        XMLInputFactory factory = XMLInputFactory.newFactory();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        factory.setProperty(XMLInputFactory.IS_REPLACING_ENTITY_REFERENCES, false);
        factory.setXMLResolver((publicId, systemId, baseUri, namespace) -> {
            throw new XMLStreamException("external entity");
        });
        Set<String> ids = new LinkedHashSet<>();
        try {
            var reader = factory.createXMLStreamReader(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
            try {
                boolean entry = false;
                while (reader.hasNext()) {
                    int event = reader.next();
                    if (event == XMLStreamConstants.DTD) return List.of();
                    if (event != XMLStreamConstants.START_ELEMENT && event != XMLStreamConstants.END_ELEMENT) continue;
                    if (ATOM.equals(reader.getNamespaceURI()) && "entry".equals(reader.getLocalName())) {
                        entry = event == XMLStreamConstants.START_ELEMENT;
                    } else if (entry && event == XMLStreamConstants.START_ELEMENT
                            && YOUTUBE.equals(reader.getNamespaceURI()) && "videoId".equals(reader.getLocalName())) {
                        String id = reader.getElementText().trim();
                        if (id.matches("[A-Za-z0-9_-]{11}")) ids.add(id);
                        if (ids.size() >= MAX_IDS) break;
                    }
                }
            } finally {
                reader.close();
            }
        } catch (XMLStreamException malformed) {
            return List.of();
        }
        return List.copyOf(ids);
    }
}
