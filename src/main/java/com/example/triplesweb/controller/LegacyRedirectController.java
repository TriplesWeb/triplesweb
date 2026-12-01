package com.example.triplesweb.controller;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriUtils;

@Controller
public class LegacyRedirectController {

    private static final Map<String, String> PAGES = Map.ofEntries(
            Map.entry("/main", "/"),
            Map.entry("/triples/overview", "/about"),
            Map.entry("/triples/members", "/about/members"),
            Map.entry("/triples/artist", "/about/members"),
            Map.entry("/triples/album", "/about/albums"),
            Map.entry("/triples/unit", "/about/units"),
            Map.entry("/triples/chemistry", "/about/chemistry"),
            Map.entry("/triples/chemistry-en", "/about/chemistry?lang=en"),
            Map.entry("/cosmo/objekt", "/cosmo/objekts"),
            Map.entry("/cosmo/objekt/favorites", "/cosmo/objekts/favorites"),
            Map.entry("/cosmo/transfers", "/cosmo/objekts/transfers"),
            Map.entry("/gravity", "/cosmo/gravity"),
            Map.entry("/archive", "/media/archive"),
            Map.entry("/archive/all", "/media/archive/all"),
            Map.entry("/archive/image_archive", "/media/archive"),
            Map.entry("/archive/video_archive", "/media/archive?type=video"),
            Map.entry("/archive/image_archive/all", "/media/archive/all"),
            Map.entry("/archive/video_archive/all", "/media/archive/all"),
            Map.entry("/media", "/media/official"),
            Map.entry("/media_new", "/media/official/new"),
            Map.entry("/cosmo/event", "/info/events"),
            Map.entry("/shop", "/info/goods"),
            Map.entry("/activities/voting", "/info/voting"),
            Map.entry("/add", "/schedule/new"),
            Map.entry("/myposts", "/account/posts"),
            Map.entry("/mypage", "/account"));

    private static final Map<Pattern, String> DETAILS = Map.ofEntries(
            Map.entry(Pattern.compile("/triples/artist/(?<id>[0-9]+)"), "/about/members/${id}"),
            Map.entry(Pattern.compile("/triples/album/(?<id>[0-9]+)"), "/about/albums/${id}"),
            Map.entry(Pattern.compile("/triples/unit/(?<id>[0-9]+)"), "/about/units/${id}"),
            Map.entry(Pattern.compile("/cosmo/profile/(?<nick>[^/]+)"), "/cosmo/profiles/${nick}"),
            Map.entry(Pattern.compile("/(?:article/)?(?<board>trade|sell)(?<tail>/(?:new|[0-9]+(?:/edit)?))?"), "/cosmo/${board}${tail}"),
            Map.entry(Pattern.compile("/article/(?:free|chat|all)"), "/cosmo/trade"),
            Map.entry(Pattern.compile("/article/group-orders(?:/(?:new|[0-9]+(?:/edit)?))?"), "/cosmo/trade"),
            Map.entry(Pattern.compile("/media/[^/]+/(?<id>[a-zA-Z0-9_-]{11})"), "/media/official/${id}"),
            Map.entry(Pattern.compile("/cosmo/event/(?<id>[0-9]+)"), "/info/events/${id}"),
            Map.entry(Pattern.compile("/shop/(?<id>[0-9]+)"), "/info/goods/${id}"),
            Map.entry(Pattern.compile("/edit/(?<id>[0-9]+)"), "/schedule/${id}/edit"));

    @GetMapping({
            "/main",
            "/triples/overview",
            "/triples/members",
            "/triples/artist",
            "/triples/album",
            "/triples/unit",
            "/triples/chemistry",
            "/triples/chemistry-en",
            "/cosmo/objekt",
            "/cosmo/objekt/favorites",
            "/cosmo/transfers",
            "/gravity",
            "/archive/image_archive",
            "/archive/video_archive",
            "/archive/image_archive/all",
            "/archive/video_archive/all",
            "/media_new",
            "/cosmo/event",
            "/shop",
            "/activities/voting",
            "/add",
            "/myposts",
            "/mypage",
            "/triples/artist/{id:[0-9]+}",
            "/triples/album/{id:[0-9]+}",
            "/triples/unit/{id:[0-9]+}",
            "/cosmo/profile/{nick}",
            "/{board:trade|sell}",
            "/{board:trade|sell}/{*tail}",
            "/article/{board:trade|sell}",
            "/article/{board:trade|sell}/{*tail}",
            "/article/group-orders/{*tail}",
            "/article/{board:free|chat|all}",
            "/media/{tab}/{id:[a-zA-Z0-9_-]{11}}",
            "/cosmo/event/{id:[0-9]+}",
            "/shop/{id:[0-9]+}",
            "/edit/{id:[0-9]+}"
    })
    public ResponseEntity<Void> redirect(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        String target = PAGES.get(path);
        if (target == null) {
            for (var rule : DETAILS.entrySet()) {
                var match = rule.getKey().matcher(path);
                if (match.matches()) {
                    target = match.replaceFirst(rule.getValue());
                    break;
                }
            }
        }
        if (target == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return moved(request, target);
    }

    @GetMapping(value = "/cosmo/objekt/detail/{key}", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<Void> objektDetail(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return moved(request, "/cosmo/objekts/" + path.substring("/cosmo/objekt/detail/".length()), request.getQueryString())
                .varyBy(HttpHeaders.ACCEPT).build();
    }

    @GetMapping(value = {"/archive", "/archive/all"}, headers = ArchiveController.FILTER_HEADER + "!=1")
    public ResponseEntity<Void> archive(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return moved(request, PAGES.get(path), request.getQueryString())
                .varyBy(ArchiveController.FILTER_HEADER).build();
    }

    @GetMapping(value = "/media", params = "partial!=1")
    public ResponseEntity<Void> media(HttpServletRequest request) {
        return moved(request, PAGES.get("/media"));
    }

    @GetMapping("/cosmo/objekt/member")
    public ResponseEntity<Void> objektMember(HttpServletRequest request, @RequestParam(defaultValue = "") String name) {
        String target = "/cosmo/objekts";
        if (!name.isBlank()) {
            target += "?group=members&member=" + UriUtils.encode(name.trim(), StandardCharsets.UTF_8);
        }
        return moved(request, target);
    }

    @GetMapping(value = "/cosmo/collection", params = {"nickname", "nickname!="})
    public ResponseEntity<Void> collection(HttpServletRequest request, @RequestParam String nickname) {
        if (nickname.isBlank()) {
            String query = request.getQueryString();
            String filteredQuery = query == null ? null : Arrays.stream(query.split("&", -1))
                    .filter(parameter -> {
                        String name = parameter.split("=", 2)[0];
                        return !"nickname".equals(URLDecoder.decode(name, StandardCharsets.UTF_8));
                    })
                    .collect(Collectors.joining("&"));
            return moved(request, "/cosmo/collection", filteredQuery).build();
        }
        String target = "/cosmo/profiles/" + UriUtils.encodePathSegment(nickname.trim(), StandardCharsets.UTF_8)
                + "/collection";
        return moved(request, target);
    }

    private static ResponseEntity<Void> moved(HttpServletRequest request, String target) {
        return moved(request, target, request.getQueryString()).build();
    }

    private static ResponseEntity.BodyBuilder moved(HttpServletRequest request, String target, String query) {
        if (query != null && !query.isEmpty()) {
            target += (target.contains("?") ? "&" : "?") + query;
        }
        return ResponseEntity.status(HttpStatus.MOVED_PERMANENTLY)
                .header(HttpHeaders.LOCATION, request.getContextPath() + target);
    }
}
