package com.example.triplesweb.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** 앞으로 추가할 기능은 읽기 전용 안내 화면만 제공한다. 기존 게시판에 쓰기 경로를 연결하지 않는다. */
@Controller
public class SitePagesController {
    @GetMapping("/info/voting")
    public String voting(Model model) { return pending(model, "총공"); }

    @GetMapping("/cosmo/group-orders")
    public String groupOrders() { return "redirect:/cosmo/trade"; }

    @GetMapping("/about")
    public String about(Model model) { return pending(model, "그룹 입문"); }

    @GetMapping("/account")
    public String account(Model model) { return pending(model, "마이페이지"); }

    @GetMapping("/terms")
    public String terms(Model model) { model.addAttribute("pageTitle", "이용약관"); return "navigation/policy-pending"; }

    @GetMapping("/privacy")
    public String privacy(Model model) { model.addAttribute("pageTitle", "개인정보처리방침"); return "navigation/policy-pending"; }

    @GetMapping("/policy")
    public String policy(Model model) { model.addAttribute("pageTitle", "운영정책"); return "navigation/policy-pending"; }

    private String pending(Model model, String title) {
        model.addAttribute("pageTitle", title);
        return "navigation/pending";
    }
}
