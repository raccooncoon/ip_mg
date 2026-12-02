package com.ipmg.excel;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.stereotype.Controller;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@SpringBootTest
@AutoConfigureMockMvc
@Import(UploadLimitAdviceTest.Thrower.class)
class UploadLimitAdviceTest {
    @Autowired MockMvc mvc;

    /** MockMvc는 멀티파트 한도를 적용하지 않으므로 예외를 직접 던지는 경로를 쓴다. */
    @Controller
    static class Thrower {
        @PostMapping("/test-too-large")
        String boom() { throw new MaxUploadSizeExceededException(10L * 1024 * 1024); }
    }

    @Test
    void 한도초과는_데이터화면으로_리다이렉트() throws Exception {
        mvc.perform(post("/test-too-large"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/data"))
                .andExpect(flash().attribute("error", "파일이 너무 큽니다 (최대 10MB)"));
    }
}
