package com.ipmg.policy;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class FirewallPolicyControllerTest {
    private static final String NOT_FOUND = "정책을 찾을 수 없습니다";

    @Autowired MockMvc mvc;
    @Autowired FirewallPolicyService policies;

    private Long create(String name, String source, String destination, String ports, String description) {
        return policies.create(new FirewallPolicyForm(name, source, destination, Protocol.TCP, ports,
                PolicyAction.ALLOW, description)).getId();
    }

    private static MockHttpServletRequestBuilder submit(MockHttpServletRequestBuilder req, String source,
                                                        String destination, String ports) {
        return req.param("source", source).param("destination", destination).param("protocol", "TCP")
                .param("ports", ports).param("action", "ALLOW");
    }

    @Test
    void 등록후_목록으로_리다이렉트() throws Exception {
        mvc.perform(submit(post("/policies"), "10.0.0.0/24", "192.168.1.10", "443").param("name", "웹 허용"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/policies"))
                .andExpect(flash().attributeExists("message"));

        mvc.perform(get("/policies"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("웹 허용")))
                .andExpect(content().string(containsString("10.0.0.0/24")))
                .andExpect(content().string(containsString("허용")));
    }

    @Test
    void 전체주소는_목록에서_any로_표시() throws Exception {
        mvc.perform(submit(post("/policies"), "any", "10.0.0.5", "22"))
                .andExpect(status().is3xxRedirection());

        mvc.perform(get("/policies"))
                .andExpect(content().string(containsString(">any<")))
                .andExpect(content().string(not(containsString("0.0.0.0/0"))));
    }

    @Test
    void 중복은_폼에_오류() throws Exception {
        create(null, "10.0.0.1", "10.0.0.2", "80", null);

        mvc.perform(submit(post("/policies"), "10.0.0.1", "10.0.0.2", "80"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"source\"")))
                .andExpect(content().string(containsString("동일한 정책이 이미 있습니다")));
    }

    @Test
    void 포트형식오류는_폼에_오류() throws Exception {
        mvc.perform(submit(post("/policies"), "10.0.0.1", "10.0.0.2", "80,abc"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("포트 형식이 잘못되었습니다")));
    }

    @Test
    void 잘못된_출발지는_폼에_오류() throws Exception {
        mvc.perform(submit(post("/policies"), "10.0.0.300", "10.0.0.2", "80"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("올바른 IPv4 주소가 아닙니다")));
    }

    @Test
    void 잘못된_목적지는_폼에_오류() throws Exception {
        mvc.perform(submit(post("/policies"), "10.0.0.1", "2001:db8::1", "80"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("IPv4만 지원합니다")));
    }

    @Test
    void 출발지누락_검증오류() throws Exception {
        mvc.perform(submit(post("/policies"), "", "10.0.0.2", "80"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("출발지를 입력하세요")));
    }

    @Test
    void 텍스트필터는_대소문자_무시_부분일치() throws Exception {
        create("Web-Allow", "10.0.0.1", "10.0.0.2", "80", null);
        create("DB", "10.0.1.1", "10.0.1.2", "3306", null);

        mvc.perform(get("/policies").param("q", " WEB-al "))
                .andExpect(content().string(containsString("Web-Allow")))
                .andExpect(content().string(not(containsString("3306"))));
    }

    @Test
    void 텍스트필터는_포트와_설명도_검색() throws Exception {
        create("A", "10.0.0.1", "10.0.0.2", "8080", "프록시 서버");
        create("B", "10.0.1.1", "10.0.1.2", "3306", null);

        mvc.perform(get("/policies").param("q", "8080"))
                .andExpect(content().string(containsString("프록시 서버")))
                .andExpect(content().string(not(containsString("10.0.1.1<"))));
        mvc.perform(get("/policies").param("q", "프록시"))
                .andExpect(content().string(containsString("8080")))
                .andExpect(content().string(not(containsString("10.0.1.1<"))));
    }

    @Test
    void 텍스트필터는_출발지로도_검색_any는_any로_검색() throws Exception {
        create("A", "any", "10.0.0.2", "80", null);
        create("B", "10.0.1.1", "10.0.1.2", "3306", null);

        mvc.perform(get("/policies").param("q", "10.0.1.1"))
                .andExpect(content().string(containsString("3306")))
                .andExpect(content().string(not(containsString("10.0.0.2<"))));
        mvc.perform(get("/policies").param("q", "any"))
                .andExpect(content().string(containsString("10.0.0.2<")))
                .andExpect(content().string(not(containsString("3306"))));
    }

    @Test
    void 수정화면에_기존값_any는_any로() throws Exception {
        Long id = create("웹", "any", "10.0.0.2", "443", null);

        mvc.perform(get("/policies/" + id + "/edit"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"any\"")))
                .andExpect(content().string(containsString("value=\"10.0.0.2\"")))
                .andExpect(content().string(containsString("value=\"웹\"")));
    }

    @Test
    void 수정하면_저장되고_목록으로() throws Exception {
        Long id = create(null, "10.0.0.1", "10.0.0.2", "80", null);

        mvc.perform(submit(post("/policies/" + id), "10.0.0.9", "10.0.0.2", "80"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/policies"));

        assertEquals("10.0.0.9", policies.findById(id).orElseThrow().getSource());
    }

    @Test
    void 다른정책과_같아지게_수정하면_폼에_오류() throws Exception {
        create(null, "10.0.0.1", "10.0.0.2", "80", null);
        Long id = create(null, "10.0.0.3", "10.0.0.2", "80", null);

        mvc.perform(submit(post("/policies/" + id), "10.0.0.1", "10.0.0.2", "80"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("동일한 정책이 이미 있습니다")));
    }

    @Test
    void 삭제() throws Exception {
        Long id = create("지울정책", "10.0.0.1", "10.0.0.2", "80", null);

        mvc.perform(post("/policies/" + id + "/delete"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/policies"));

        mvc.perform(get("/policies"))
                .andExpect(content().string(not(containsString("지울정책"))));
    }

    @Test
    void 없는정책_수정화면은_목록으로() throws Exception {
        mvc.perform(get("/policies/9999/edit"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/policies"))
                .andExpect(flash().attribute("error", NOT_FOUND));
    }

    @Test
    void 없는정책_수정저장은_목록으로() throws Exception {
        mvc.perform(submit(post("/policies/9999"), "10.0.0.1", "10.0.0.2", "80"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/policies"))
                .andExpect(flash().attribute("error", NOT_FOUND));
    }

    @Test
    void 없는정책_삭제는_목록으로() throws Exception {
        mvc.perform(post("/policies/9999/delete"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/policies"))
                .andExpect(flash().attribute("error", NOT_FOUND));
    }

    @Test
    void 데이터는_이스케이프되어_출력() throws Exception {
        create("<script>x</script>", "10.0.0.1", "10.0.0.2", "80", null);

        mvc.perform(get("/policies"))
                .andExpect(content().string(not(containsString("<script>x"))))
                .andExpect(content().string(containsString("&lt;script&gt;")));
    }
 
    @Test
    void 설명_2000자_초과는_폼에_오류_200() throws Exception {
        mvc.perform(submit(post("/policies"), "10.0.0.0/24", "192.168.1.10", "443")
                        .param("description", "가".repeat(2001)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("설명은 2000자 이하로 입력하세요")));
    }

    @Test
    void 설명_300자는_저장된다() throws Exception {
        mvc.perform(submit(post("/policies"), "10.0.0.0/24", "192.168.1.10", "443")
                        .param("description", "가".repeat(300)))
                .andExpect(status().is3xxRedirection());
    }
}
