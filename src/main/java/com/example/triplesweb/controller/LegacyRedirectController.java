package com.example.triplesweb.controller;

import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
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
            Map.entry("/triples/chemistry/picker", "/about/chemistry/picker"),
            Map.entry("/cosmo/objekt", "/cosmo/objekts"),
            Map.entry("/cosmo/objekt/more", "/cosmo/objekts/more"),
            Map.entry("/cosmo/objekt/pulse", "/cosmo/objekts/pulse"),
            Map.entry("/cosmo/objekt/favorites", "/cosmo/objekts/favorites"),
            Map.entry("/cosmo/objekt/supplies", "/cosmo/objekts/supplies"),
            Map.entry("/cosmo/transfers", "/cosmo/objekts/transfers"),
            Map.entry("/cosmo/collection/suggest", "/cosmo/profiles/suggest"),
            Map.entry("/gravity", "/cosmo/gravity"),
            Map.entry("/archive", "/media/archive"),
            Map.entry("/archive/all", "/media/archive/all"),
            Map.entry("/archive/admin-forms", "/media/archive/admin-forms"),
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
            Map.entry(Pattern.compile("/triples/artist/(?<id>[0-9]+)(?<tail>/feeds)?"), "/about/members/${id}${tail}"),
            Map.entry(Pattern.compile("/triples/album/(?<id>[0-9]+)"), "/about/albums/${id}"),
            Map.entry(Pattern.compile("/triples/unit/(?<id>[0-9]+)"), "/about/units/${id}"),
            Map.entry(Pattern.compile("/cosmo/objekt/detail/(?<tail>[^/]+(?:/(?:download/[^/]+|issued|lookup|owner|transfers))?)"), "/cosmo/objekts/${tail}"),
            Map.entry(Pattern.compile("/cosmo/profile/(?<nick>[^/]+)"), "/cosmo/profiles/${nick}"),
            Map.entry(Pattern.compile("/(?:article/)?(?<board>trade|sell)(?<tail>/(?:new|objekt-options|[0-9]+(?:/edit)?))?"), "/cosmo/${board}${tail}"),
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
            "/triples/chemistry/picker",
            "/cosmo/objekt",
            "/cosmo/objekt/more",
            "/cosmo/objekt/pulse",
            "/cosmo/objekt/favorites",
            "/cosmo/objekt/supplies",
            "/cosmo/transfers",
            "/cosmo/collection/suggest",
            "/gravity",
            "/archive",
            "/archive/all",
            "/archive/admin-forms",
            "/archive/image_archive",
            "/archive/video_archive",
            "/archive/image_archive/all",
            "/archive/video_archive/all",
            "/media",
            "/media_new",
            "/cosmo/event",
            "/shop",
            "/activities/voting",
            "/add",
            "/myposts",
            "/mypage",
            "/triples/artist/{id:[0-9]+}",
            "/triples/artist/{id:[0-9]+}/feeds",
            "/triples/album/{id:[0-9]+}",
            "/triples/unit/{id:[0-9]+}",
            "/cosmo/objekt/detail/{*tail}",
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

    @GetMapping("/cosmo/objekt/member")
    public ResponseEntity<Void> objektMember(HttpServletRequest request, @RequestParam(defaultValue = "") String name) {
        String target = "/cosmo/objekts";
        if (!name.isBlank()) {
            target += "?group=members&member=" + UriUtils.encode(name.trim(), StandardCharsets.UTF_8);
        }
        return moved(request, target);
    }

    @GetMapping(value = {"/cosmo/collection", "/cosmo/collection/more"}, params = {"nickname", "nickname!="})
    public ResponseEntity<Void> collection(HttpServletRequest request, @RequestParam String nickname) {
        if (nickname.isBlank()) {
            return ResponseEntity.status(HttpStatus.MOVED_PERMANENTLY)
                    .header(HttpHeaders.LOCATION, request.getContextPath() + "/cosmo/collection")
                    .build();
        }
        String target = "/cosmo/profiles/" + UriUtils.encodePathSegment(nickname.trim(), StandardCharsets.UTF_8)
                + "/collection";
        if (request.getRequestURI().endsWith("/more")) target += "/more";
        return moved(request, target);
    }

    private static ResponseEntity<Void> moved(HttpServletRequest request, String target) {
        String query = request.getQueryString();
        if (query != null && !query.isEmpty()) {
            target += (target.contains("?") ? "&" : "?") + query;
        }
        return ResponseEntity.status(HttpStatus.MOVED_PERMANENTLY)
                .header(HttpHeaders.LOCATION, request.getContextPath() + target)
                .build();
    }
}
