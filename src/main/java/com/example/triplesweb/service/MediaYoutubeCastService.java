package com.example.triplesweb.service;

import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.media.MediaHashtags;
import org.springframework.stereotype.Service;
import org.springframework.util.ConcurrentLruCache;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class MediaYoutubeCastService {
    private static final int MAX_LOOKUPS_PER_HOUR = 100;

    private final YoutubeDataApiClient youtube;
    private final ConcurrentLruCache<Lookup, String> descriptions = new ConcurrentLruCache<>(2048, this::fetchDescription);
    private Instant requestHour = Instant.EPOCH;
    private int lookupCount;

    public MediaYoutubeCastService(YoutubeDataApiClient youtube) {
        this.youtube = youtube;
    }

    public String description(String youtubeId) {
        if (youtubeId == null || youtubeId.isBlank() || !youtube.hasApiKey()) return "";
        return descriptions.get(new Lookup(youtubeId, Instant.now().truncatedTo(ChronoUnit.HOURS)));
    }

    public List<String> findMembers(String youtubeId) {
        return MediaHashtags.taggedTripleSMembers(null, description(youtubeId));
    }

    private String fetchDescription(Lookup lookup) {
        if (!reserveLookup(lookup.hour())) return "";
        String text = youtube.fetchDescription(lookup.youtubeId());
        return text == null ? "" : text;
    }

    private synchronized boolean reserveLookup(Instant hour) {
        if (hour.isAfter(requestHour)) {
            requestHour = hour;
            lookupCount = 0;
        }
        if (lookupCount >= MAX_LOOKUPS_PER_HOUR) return false;
        lookupCount++;
        return true;
    }

    private record Lookup(String youtubeId, Instant hour) {}
}
