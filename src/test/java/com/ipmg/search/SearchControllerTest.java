package com.ipmg.search;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ipmg.ip.IpRecordForm;
import com.ipmg.ip.IpRecordService;
import com.ipmg.ip.IpStatus;
import com.ipmg.policy.FirewallPolicyForm;
import com.ipmg.policy.FirewallPolicyService;
import com.ipmg.policy.PolicyAction;
import com.ipmg.policy.Protocol;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SearchControllerTest {
    @Autowired MockMvc mvc;
    @Autowired IpRecordService ips;
    @Autowired FirewallPolicyService policies;

    @Test
    void 첫화면에_검색창() throws Exception {
        mvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"q\"")))
                .andExpect(content().string(containsString("autofocus")))
                .andExpect(content().string(containsString("href=\"/ips\"")))
                .andExpect(content().string(containsString("href=\"/policies\"")))
                .andExpect(content().string(containsString("href=\"/data\"")))
                .andExpect(content().string(containsString("/app.css")));
    }

    @Test
    void 사용중_표시() throws Exception {
        ips.create(new IpRecordForm("10.0.1.25", "김철수", "API 서버", IpStatus.IN_USE, null));
        policies.create(new FirewallPolicyForm("FW-110", "any", "10.0.1.25", Protocol.TCP, "443",
                PolicyAction.ALLOW, "외부 HTTPS 공개"));
        policies.create(new FirewallPolicyForm("FW-101", "10.0.1.25", "10.0.2.10", Protocol.TCP, "5432",
                PolicyAction.ALLOW, "API to DB"));
        policies.create(new FirewallPolicyForm("FW-900", "0.0.0.0/0", "0.0.0.0/0", Protocol.ANY, null,
                PolicyAction.DENY, "기본 차단"));

        mvc.perform(get("/").param("q", " 10.0.1.25 "))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("사용 중")))
                .andExpect(content().string(containsString("김철수")))
                .andExpect(content().string(containsString("API 서버")))
                .andExpect(content().string(containsString("FW-101")))
                .andExpect(content().string(containsString("5432")))
                .andExpect(content().string(containsString("전체 대상(any) 정책 1건")))
                .andExpect(content().string(containsString("FW-900")))
                .andExpect(content().string(not(containsString("0.0.0.0/0"))))
                .andExpect(content().string(not(containsString("이 IP로 등록"))));
    }

    @Test
    void 대역에_포함된_IP() throws Exception {
        ips.create(new IpRecordForm("10.0.1.0/24", "인프라팀", "서버 대역", IpStatus.RESERVED, null));

        mvc.perform(get("/").param("q", "10.0.1.77"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("대역에 포함 — 예약")))
                .andExpect(content().string(containsString("포함된 대역")))
                .andExpect(content().string(containsString("10.0.1.0/24")))
                .andExpect(content().string(containsString("href=\"/ips/new?address=10.0.1.77\"")));
    }

    @Test
    void 미등록_등록버튼() throws Exception {
        mvc.perform(get("/").param("q", "192.168.0.1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("기록 없음")))
                .andExpect(content().string(containsString("href=\"/ips/new?address=192.168.0.1\"")));
    }

    @Test
    void 잘못된입력_오류메시지_200() throws Exception {
        String message;
        try {
            com.ipmg.common.IpRange.parse("10.0.1.300");
            throw new AssertionError("expected InvalidIpException");
        } catch (com.ipmg.common.InvalidIpException e) {
            message = e.getMessage();
        }
        mvc.perform(get("/").param("q", "10.0.1.300"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(message)));
    }
}
