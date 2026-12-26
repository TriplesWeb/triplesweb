package com.example.triplesweb.controller;

import com.example.triplesweb.service.CosmoPublicApi;
import com.example.triplesweb.service.ArtistSnapshotService;
import com.example.triplesweb.service.CosmoCollectionService;
import com.example.triplesweb.util.MemberPortraitOptions;
import com.example.triplesweb.util.ObjektCatalogSort;
import com.example.triplesweb.util.ObjektFilterOrder;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Controller
public class CosmoCollectionController {
    @SuppressWarnings("unchecked")
    private static List<String> stringList(Object value) {
        if (!(value instanceof List<?> list)) return List.of();
        List<String> out = new ArrayList<>();
        for (Object item : list) {
            if (item != null && !item.toString().isBlank()) out.add(item.toString());
        }
        return out;
    }

    private static Map<String, List<String>> stringListMap(Object value) {
        if (!(value instanceof Map<?, ?> map)) return Map.of();
        Map<String, List<String>> out = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() == null) continue;
            List<String> numbers = stringList(entry.getValue());
            if (numbers.isEmpty()) continue;
            out.put(entry.getKey().toString(), numbers);
        }
        return out;
    }

    private final CosmoCollectionService collections;
    private final ArtistSnapshotService artists;

    public CosmoCollectionController(CosmoCollectionService collections, ArtistSnapshotService artists) {
        this.collections = collections;
        this.artists = artists;
    }

    @GetMapping({"/cosmo/collection", "/cosmo/profiles/{nickname}/collection"})
    public String collection(@PathVariable(required = false) String nickname,
                             @RequestParam(name = "nickname", required = false) String legacyNickname,
                             @RequestParam(defaultValue = "0") int page,
                             @RequestParam(defaultValue = "") String member,
                             @RequestParam(required = false) List<String> season,
                             @RequestParam(name = "class", required = false) List<String> objektClass,
                             @RequestParam(name = "q", defaultValue = "") String query,
                             @RequestParam(defaultValue = "all") String group,
                             @RequestParam(defaultValue = "all") String kind,
                             @RequestParam(defaultValue = "latest") String sort,
                             Model model) {
        model.addAttribute("query", nickname == null ? "" : nickname.trim());
        model.addAttribute("kindByClassJson", "{}");
        if (nickname == null && legacyNickname == null) return "cosmo/collection";
        if (nickname == null || nickname.isBlank()) {
            model.addAttribute("collectionError", "없는 닉네임 입니다.");
            return "cosmo/collection";
        }
        try {
            Map<String, Object> view = collections.search(nickname, page, member,
                    season == null ? List.of() : season,
                    objektClass == null ? List.of() : objektClass,
                    query, group, kind, sort);
            model.addAllAttributes(view);
            model.asMap().remove("allCards");
            model.addAttribute("kindByClassJson", ObjektCatalogSort.kindByClassJson(stringListMap(view.get("kindByClass"))));
            model.asMap().remove("kindByClass");
            if (view.get("selectedKind") == null) model.addAttribute("selectedKind", "all");
            if (view.get("selectedKindLabel") == null) model.addAttribute("selectedKindLabel", "전체");
            if (view.get("selectedSort") == null) model.addAttribute("selectedSort", "latest");
            if (view.get("kindOptions") == null) model.addAttribute("kindOptions", List.of());
            model.addAttribute("hasCollection", true);
            Set<String> rawMembers = new LinkedHashSet<>(stringList(view.get("filterMembers")));
            Set<String> seasons = new LinkedHashSet<>(stringList(view.get("filterSeasons")));
            Set<String> classes = new LinkedHashSet<>(stringList(view.get("filterClasses")));
            List<Map<String, Object>> picker = MemberPortraitOptions.forObjektFilter(
                    MemberPortraitOptions.soloMemberNames(rawMembers), artists.findAll());
            String selectedMember = String.valueOf(view.getOrDefault("selectedMember", ""));
            for (Map<String, Object> option : picker) {
                option.put("active", MemberPortraitOptions.sameMember(selectedMember, String.valueOf(option.get("value"))));
            }
            model.addAttribute("memberPickerOptions", picker);
            List<String> selectedSeasons = stringList(view.get("selectedSeasons"));
            List<String> selectedClasses = stringList(view.get("selectedClasses"));
            List<Map<String, Object>> seasonChoices = new ArrayList<>();
            for (String value : ObjektFilterOrder.sortedSeasons(seasons)) {
                seasonChoices.add(Map.of("value", value, "selected", selectedSeasons.stream().anyMatch(value::equalsIgnoreCase)));
            }
            List<Map<String, Object>> classChoices = new ArrayList<>();
            for (String value : classes.stream().sorted(String.CASE_INSENSITIVE_ORDER).toList()) {
                classChoices.add(Map.of("value", value, "selected", selectedClasses.stream().anyMatch(value::equalsIgnoreCase)));
            }
            model.addAttribute("seasonChoices", seasonChoices);
            model.addAttribute("classChoices", classChoices);
            model.addAttribute("hasSeasonFilter", seasonChoices.stream().anyMatch(choice -> Boolean.TRUE.equals(choice.get("selected"))));
            model.addAttribute("hasClassFilter", classChoices.stream().anyMatch(choice -> Boolean.TRUE.equals(choice.get("selected"))));
        } catch (CosmoCollectionService.NicknameNotFoundException ex) {
            model.addAttribute("nicknameNotFound", true);
            model.addAttribute("collectionError", ex.getMessage());
        } catch (IllegalArgumentException ex) {
            model.addAttribute("collectionError", ex.getMessage());
        } catch (CosmoPublicApi.Unavailable ex) {
            model.addAttribute("collectionError", ex.getMessage());
        } catch (RuntimeException ex) {
            model.addAttribute("collectionError", "소유 오브젝트를 바로 불러오지 못했습니다. 잠시 후 다시 검색해 주세요.");
        }
        return "cosmo/collection";
    }

    @GetMapping({"/cosmo/profiles/suggest", "/cosmo/collection/suggest"})
    @ResponseBody
    public Map<String, Object> suggest(@RequestParam(defaultValue = "") String q) {
        return Map.of("items", collections.suggestNicknames(q, 8));
    }

    @GetMapping({"/cosmo/profiles/{nickname}/collection/more", "/cosmo/collection/more"})
    @ResponseBody
    public ResponseEntity<Map<String, Object>> more(@PathVariable(required = false) String nickname,
                                                    @RequestParam(name = "nickname", required = false) String legacyNickname,
                                                    @RequestParam(defaultValue = "1") int page,
                                                    @RequestParam(defaultValue = "") String member,
                                                    @RequestParam(required = false) List<String> season,
                                                    @RequestParam(name = "class", required = false) List<String> objektClass,
                                                    @RequestParam(name = "q", defaultValue = "") String query,
                                                    @RequestParam(defaultValue = "all") String group,
                                                    @RequestParam(defaultValue = "all") String kind,
                                                    @RequestParam(defaultValue = "latest") String sort) {
        if (nickname == null && legacyNickname == null) return ResponseEntity.badRequest().build();
        String requestedNickname = nickname == null ? legacyNickname : nickname;
        try {
            Map<String, Object> view = collections.search(requestedNickname, Math.max(0, page), member,
                    season == null ? List.of() : season,
                    objektClass == null ? List.of() : objektClass,
                    query, group, kind, sort, false);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("items", view.getOrDefault("cards", List.of()));
            body.put("page", view.get("page"));
            body.put("pageSize", view.get("pageSize"));
            body.put("ownedCount", view.get("ownedCount"));
            body.put("filteredCount", view.get("filteredCount"));
            body.put("hasMore", Boolean.TRUE.equals(view.get("hasMore")));
            body.put("nextPage", view.get("nextPage"));
            body.put("loading", Boolean.TRUE.equals(view.get("loading")));
            return ResponseEntity.ok(body);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of(
                    "error", ex.getMessage(), "items", List.of(), "hasMore", false));
        } catch (CosmoPublicApi.Unavailable ex) {
            return ResponseEntity.status(503).body(Map.of(
                    "error", ex.getMessage(), "items", List.of(), "hasMore", false));
        } catch (RuntimeException ex) {
            return ResponseEntity.status(503).body(Map.of(
                    "error", "소유 오브젝트를 바로 불러오지 못했습니다.", "items", List.of(), "hasMore", false));
        }
    }
}
