package com.example.triplesweb.controller;

import com.example.triplesweb.entity.Article;
import com.example.triplesweb.repository.ArticleRepository;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 로그인 사용자 본인 게시글 목록.
 * URL: {@code GET /account/posts}
 * 레이어: Optional — ArticleRepository 직접 사용(Repository 단독 허용).
 */
@Controller
public class MyPostController {
    @Autowired
    private ArticleRepository articleRepository;

    @GetMapping("/account/posts")
    public String myArticles(HttpSession session, Model model) {
        String userId = (String) session.getAttribute("userId");
        if (userId == null) {
            return "redirect:/login";
        }

        List<Article> myList = articleRepository.findByUserId(userId, Sort.by(Sort.Direction.DESC, "formattedCreatedAt"));

        // boardName 같이 넣어야 하므로 map 변환
        List<Map<String, Object>> mappedResult = myList.stream().filter(article -> java.util.Arrays.asList("trade", "sell", "group-orders").contains(article.getCategory())).map(article -> {
            Map<String, Object> map = new HashMap<>();
            map.put("title", article.getTitle());
            if ("trade".equals(article.getCategory()) || "sell".equals(article.getCategory())) {
                map.put("href", "/cosmo/" + article.getCategory() + "/" + article.getId());
            }

            String boardName = switch (article.getCategory()) {

                case "trade" -> "교환게시판";
                case "sell" -> "거래게시판";
                case "group-orders" -> "분철게시판";
                default -> "기타";
            };
            map.put("boardName", boardName);
            return map;
        }).toList();

        model.addAttribute("resultList", mappedResult);
        model.addAttribute("keyword", "내가 작성한 글");
        return "members/myposts";
    }

}
