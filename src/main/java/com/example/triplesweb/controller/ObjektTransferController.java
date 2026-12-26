package com.example.triplesweb.controller;

import com.example.triplesweb.service.CosmoPublicApi;
import com.example.triplesweb.service.ObjektTransferService;
import org.springframework.http.ResponseEntity;
import org.springframework.http.CacheControl;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.ui.Model;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

@Controller
public class ObjektTransferController {
    private final ObjektTransferService transfers;
    public ObjektTransferController(ObjektTransferService transfers) { this.transfers = transfers; }

    @GetMapping("/cosmo/objekts/transfers")
    public String page(@RequestParam(defaultValue = "") String nickname,
            @RequestParam(defaultValue = "") String chain, Model model) {
        model.addAttribute("nickname", nickname);
        model.addAttribute("nicknameQuery", URLEncoder.encode(nickname, StandardCharsets.UTF_8));
        model.addAttribute("baseEnabled", transfers.baseEnabled());
        model.addAttribute("baseSelected", transfers.baseEnabled() && !"legacy".equals(chain));
        return "cosmo/transfers";
    }

    // TODO: 다음 PR에서 이전 API 주소 매핑을 제거한다.
    @GetMapping({"/api/cosmo/objekts/transfers", "/api/objekt/transfers"})
    @ResponseBody
    public ResponseEntity<Map<String, Object>> account(@RequestParam String nickname,
            @RequestParam(defaultValue = "") String cursorTimestamp, @RequestParam(defaultValue = "") String cursorId,
            @RequestParam(defaultValue = "") String chain) {
        try {
            String account = nickname.trim();
            boolean useBase = "base".equals(chain) || (chain.isBlank()
                    && account.matches("(?i)0x[0-9a-f]{40}") && transfers.baseEnabled());
            return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                    .body(transfers.account(account, cursorTimestamp, cursorId, useBase));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().cacheControl(CacheControl.noStore())
                    .body(Map.of("message", "닉네임과 다음 페이지 정보를 확인해 주세요."));
        } catch (CosmoPublicApi.Unavailable e) {
            return ResponseEntity.status(503).cacheControl(CacheControl.noStore())
                    .body(Map.of("message", e.getMessage()));
        } catch (RuntimeException e) {
            return ResponseEntity.status(503).cacheControl(CacheControl.noStore())
                    .body(Map.of("message", "전송 내역을 불러오지 못했습니다. 잠시 후 다시 조회해 주세요."));
        }
    }
}
