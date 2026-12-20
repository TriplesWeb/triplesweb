package com.example.triplesweb.service;

import com.example.triplesweb.media.MediaNavRelocation;
import com.example.triplesweb.media.MediaNavRelocation.Destination;
import com.example.triplesweb.media.MediaNavRelocation.Label;
import com.example.triplesweb.media.MediaNavRelocation.Tab;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;

@EnabledIfEnvironmentVariable(named = "MEDIA_NAV_DELETE_SNAPSHOT", matches = ".+")
class MediaNavDeleteDryRunTest {
    @Test
    void plansEveryDeletionIndependentlyFromTheSnapshot() throws Exception {
        Path snapshot = Path.of(System.getenv("MEDIA_NAV_DELETE_SNAPSHOT")).toAbsolutePath();
        var mapper = new ObjectMapper();
        JsonNode input = mapper.readTree(snapshot.toFile());
        List<Tab> tabs = new ArrayList<>();
        for (JsonNode tab : input.required("tabs")) {
            List<Label> subs = new ArrayList<>();
            for (JsonNode sub : tab.required("subsections")) {
                if (!"all".equals(sub.required("key").asText())) subs.add(label(sub, subs.size()));
            }
            String key = tab.required("key").asText();
            if (!"pool".equals(key) && !"all".equals(key)) tabs.add(new Tab(label(tab, tabs.size()), subs));
        }

        var relocation = new MediaNavRelocation(tabs);
        Map<String, Map<String, Map<String, Integer>>> result = new TreeMap<>();
        JsonNode rows = input.required("rows");
        for (Tab tab : tabs) {
            String key = tab.label().key();
            result.put("deleteTab:" + key, counts(rows, key, relocation.deleteTab(key)));
            for (Label sub : tab.subsections()) {
                result.put("deleteSub:" + key + "/" + sub.key(),
                        counts(rows, key, relocation.deleteSubsection(key, sub.key())));
            }
        }
        mapper.writerWithDefaultPrettyPrinter().writeValue(snapshot.resolveSibling("nav-delete-plan.json").toFile(), result);
    }

    private static Label label(JsonNode row, int order) {
        return new Label(row.required("key").asText(), row.required("label").asText(), order);
    }

    private static Map<String, Map<String, Integer>> counts(JsonNode rows, String tab,
                                                             Function<String, Destination> plan) {
        Map<String, Map<String, Integer>> result = new TreeMap<>();
        for (JsonNode row : rows) {
            if (!tab.equals(row.required("tab").asText())) continue;
            String previous = row.required("subsection").asText(null);
            Destination destination = plan.apply(previous);
            if (destination == null) continue;
            result.computeIfAbsent(String.valueOf(previous), key -> new TreeMap<>())
                    .merge(destination.tab() + "/" + destination.subsection(), 1, Integer::sum);
        }
        return result;
    }
}
