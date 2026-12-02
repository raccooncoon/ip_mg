package com.ipmg.ip;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class IpRecordControllerTest {
    private static final String NOT_FOUND = "기록을 찾을 수 없습니다";

    @Autowired MockMvc mvc;
    @Autowired IpRecordService ips;

    private Long create(String address, IpStatus status, String owner) {
        return ips.create(new IpRecordForm(address, owner, null, status, null)).getId();
    }

    @Test
    void 등록후_목록으로_리다이렉트() throws Exception {
        mvc.perform(post("/ips").param("address", "10.0.1.25").param("status", "IN_USE"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ips"))
                .andExpect(flash().attributeExists("message"));

        mvc.perform(get("/ips"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("10.0.1.25")));
    }

    @Test
    void 정규화안내() throws Exception {
        mvc.perform(post("/ips").param("address", "10.0.1.5/24").param("status", "RESERVED"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("message", "10.0.1.0/24(으)로 저장했습니다"));
    }

    @Test
    void 중복은_폼에_오류() throws Exception {
        create("10.0.1.25", IpStatus.IN_USE, null);

        mvc.perform(post("/ips").param("address", "10.0.1.25").param("status", "IN_USE"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"address\"")))
                .andExpect(content().string(containsString("이미 등록된 주소입니다")));
    }

    @Test
    void 주소누락_검증오류() throws Exception {
        mvc.perform(post("/ips").param("address", "").param("status", "IN_USE"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("주소를 입력하세요")));
    }

    @Test
    void 잘못된주소는_폼에_오류_200() throws Exception {
        mvc.perform(post("/ips").param("address", "10.0.1.300").param("status", "IN_USE"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("올바른 IPv4 주소가 아닙니다")));
    }

    @Test
    void 상태누락_검증오류() throws Exception {
        mvc.perform(post("/ips").param("address", "10.0.1.25"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("상태를 선택하세요")));
    }

    @Test
    void 새로등록_주소미리채움() throws Exception {
        mvc.perform(get("/ips/new").param("address", "192.168.0.1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"192.168.0.1\"")));
    }

    @Test
    void 상태필터() throws Exception {
        create("10.0.1.1", IpStatus.IN_USE, null);
        create("10.0.1.2", IpStatus.FREE, null);

        mvc.perform(get("/ips").param("status", "FREE"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("10.0.1.2<")))
                .andExpect(content().string(not(containsString("10.0.1.1<"))));
    }

    @Test
    void 텍스트필터는_사용자_부분일치() throws Exception {
        create("10.0.1.1", IpStatus.IN_USE, "김철수");
        create("10.0.1.2", IpStatus.IN_USE, "박영희");

        mvc.perform(get("/ips").param("q", " 철수 "))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("10.0.1.1<")))
                .andExpect(content().string(not(containsString("10.0.1.2<"))));
    }

    @Test
    void 수정화면에_기존값() throws Exception {
        Long id = create("10.0.1.1", IpStatus.IN_USE, "김철수");

        mvc.perform(get("/ips/" + id + "/edit"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"10.0.1.1\"")))
                .andExpect(content().string(containsString("value=\"김철수\"")));
    }

    @Test
    void 수정하면_저장되고_목록으로() throws Exception {
        Long id = create("10.0.1.1", IpStatus.IN_USE, null);

        mvc.perform(post("/ips/" + id).param("address", "10.0.1.9").param("status", "FREE"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ips"));

        assertTrue(ips.findById(id).orElseThrow().getAddress().equals("10.0.1.9"));
    }

    @Test
    void 다른기록과_같은주소로_수정하면_폼에_오류() throws Exception {
        create("10.0.1.1", IpStatus.IN_USE, null);
        Long id = create("10.0.1.2", IpStatus.IN_USE, null);

        mvc.perform(post("/ips/" + id).param("address", "10.0.1.1").param("status", "IN_USE"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("이미 등록된 주소입니다")));
    }

    @Test
    void 삭제() throws Exception {
        Long id = create("10.0.1.77", IpStatus.IN_USE, null);

        mvc.perform(post("/ips/" + id + "/delete"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ips"));

        mvc.perform(get("/ips"))
                .andExpect(content().string(not(containsString("10.0.1.77"))));
    }

    @Test
    void 없는기록_수정화면은_목록으로() throws Exception {
        mvc.perform(get("/ips/9999/edit"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ips"))
                .andExpect(flash().attribute("error", NOT_FOUND));
    }

    @Test
    void 없는기록_수정저장은_목록으로() throws Exception {
        mvc.perform(post("/ips/9999").param("address", "10.0.1.1").param("status", "IN_USE"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ips"))
                .andExpect(flash().attribute("error", NOT_FOUND));
    }

    @Test
    void 없는기록_삭제는_목록으로() throws Exception {
        mvc.perform(post("/ips/9999/delete"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/ips"))
                .andExpect(flash().attribute("error", NOT_FOUND));
    }

    @Test
    void 데이터는_이스케이프되어_출력() throws Exception {
        create("10.0.1.1", IpStatus.IN_USE, "<script>x</script>");

        mvc.perform(get("/ips"))
                .andExpect(content().string(not(containsString("<script>x"))))
                .andExpect(content().string(containsString("&lt;script&gt;")));
    }
 
    @Test
    void 비고_2000자_초과는_폼에_오류_200() throws Exception {
        mvc.perform(post("/ips").param("address", "10.0.1.25").param("status", "IN_USE")
                        .param("memo", "가".repeat(2001)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("비고는 2000자 이하로 입력하세요")));
    }

    @Test
    void 비고_300자는_저장된다() throws Exception {
        mvc.perform(post("/ips").param("address", "10.0.1.26").param("status", "IN_USE")
                        .param("memo", "가".repeat(300)))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void 비고_1500자는_서비스에서_저장된다() {
        var r = ips.create(new IpRecordForm("10.0.1.27", null, null, IpStatus.IN_USE, "나".repeat(1500)));
        ips.findAllSorted();
        assertTrue(r.getId() != null && r.getMemo().length() == 1500);
    }
}
