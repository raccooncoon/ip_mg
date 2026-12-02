package com.ipmg.search;

import com.ipmg.common.InvalidIpException;
import com.ipmg.common.IpRange;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class SearchController {
    private final SearchService search;

    public SearchController(SearchService search) { this.search = search; }

    @GetMapping("/")
    public String index(@RequestParam(name = "q", defaultValue = "") String q, Model model) {
        SearchResult result = search.search(q);
        model.addAttribute("q", q.trim());
        model.addAttribute("result", result);
        model.addAttribute("shown", shownAddress(result));
        return "search";
    }

    /** 결과 카드 제목에 쓸 정규화된 주소/대역 (예: 010.000.001.025 → 10.0.1.25). */
    private static String shownAddress(SearchResult result) {
        String query = switch (result) {
            case SearchResult.Host h -> h.query();
            case SearchResult.Range r -> r.query();
            default -> null;
        };
        if (query == null) return null;
        try {
            return IpRange.parseQuery(query).map(IpRange::text).orElse(query);
        } catch (InvalidIpException e) {
            return query;
        }
    }
}
