package com.ipmg.excel;

import static com.ipmg.excel.Wb.row;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ipmg.ip.IpRecordForm;
import com.ipmg.ip.IpRecordService;
import com.ipmg.ip.IpStatus;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ExcelControllerTest {
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    @Autowired MockMvc mvc;
    @Autowired IpRecordService ips;

    private static byte[] ipBook(Object[]... dataRows) throws IOException {
        Object[][] rows = new Object[dataRows.length + 1][];
        rows[0] = row("주소", "사용자", "용도", "상태", "비고");
        System.arraycopy(dataRows, 0, rows, 1, dataRows.length);
        return new Wb().sheet("IP", rows)
                .sheet("정책", row("정책명", "출발지", "목적지", "프로토콜", "포트", "동작", "설명"))
                .stream().readAllBytes();
    }

    private static MockMultipartFile file(byte[] bytes) {
        return new MockMultipartFile("file", "x.xlsx", XLSX, bytes);
    }

    private org.springframework.test.web.servlet.ResultActions upload(byte[] bytes, String mode, MockHttpSession s)
            throws Exception {
        return mvc.perform(multipart("/data/import").file(file(bytes)).param("mode", mode).session(s));
    }

    @Test
    void 업로드시_미리보기만_저장안함() throws Exception {
        upload(ipBook(row("10.0.1.25", "kim", "web", "사용중", null)), "ADD", new MockHttpSession())
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("저장 1건 / 오류 0건")));
        assertTrue(ips.findAllSorted().isEmpty());
    }

    @Test
    void 확인시_저장() throws Exception {
        MockHttpSession s = new MockHttpSession();
        upload(ipBook(row("10.0.1.25", "kim", "web", "사용중", null)), "ADD", s).andExpect(status().isOk());
        mvc.perform(post("/data/import/confirm").session(s))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/data"))
                .andExpect(flash().attribute("message", "IP 1건, 정책 0건을 저장했습니다"));
        assertEquals(1, ips.findAllSorted().size());
        // 미리보기는 세션에서 제거됨
        mvc.perform(post("/data/import/confirm").session(s))
                .andExpect(flash().attribute("error", "미리보기가 만료되었습니다. 다시 업로드하세요"));
    }

    @Test
    void REPLACE_확인문구() throws Exception {
        upload(ipBook(row("10.0.1.25", null, null, "사용중", null)), "REPLACE", new MockHttpSession())
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("기존 데이터를 모두 지우고")))
                .andExpect(content().string(containsString("/data/import/confirm")));
    }

    @Test
    void REPLACE_시트오류면_확인버튼없음() throws Exception {
        byte[] bad = new Wb().sheet("엉뚱한시트", row("a")).stream().readAllBytes();
        upload(bad, "REPLACE", new MockHttpSession())
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("/data/import/confirm"))))
                .andExpect(content().string(containsString("시트 오류가 있어 전체 교체를 진행할 수 없습니다")));
    }

    @Test
    void 세션없이_확인() throws Exception {
        mvc.perform(post("/data/import/confirm"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/data"))
                .andExpect(flash().attribute("error", "미리보기가 만료되었습니다. 다시 업로드하세요"));
    }

    @Test
    void 확인시_DB가_바뀌었으면_오류_플래시와_세션정리() throws Exception {
        MockHttpSession s = new MockHttpSession();
        upload(ipBook(row("10.0.1.25", null, null, "사용중", null)), "ADD", s).andExpect(status().isOk());
        ips.create(new IpRecordForm("10.0.1.25", null, null, IpStatus.IN_USE, null));
        mvc.perform(post("/data/import/confirm").session(s))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/data"))
                .andExpect(flash().attributeExists("error"));
        mvc.perform(post("/data/import/confirm").session(s))
                .andExpect(flash().attribute("error", "미리보기가 만료되었습니다. 다시 업로드하세요"));
    }

    @Test
    void 취소하면_세션_미리보기_제거() throws Exception {
        MockHttpSession s = new MockHttpSession();
        upload(ipBook(row("10.0.1.25", null, null, "사용중", null)), "ADD", s).andExpect(status().isOk());
        mvc.perform(post("/data/import/cancel").session(s))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/data"));
        mvc.perform(post("/data/import/confirm").session(s))
                .andExpect(flash().attribute("error", "미리보기가 만료되었습니다. 다시 업로드하세요"));
    }

    @Test
    void 오류행은_표에_보이고_정상행만_저장() throws Exception {
        upload(ipBook(row("10.0.1.25", null, null, "사용중", null), row("bad", null, null, "사용중", null)),
                "ADD", new MockHttpSession())
                .andExpect(content().string(containsString("저장 1건 / 오류 1건")));
    }

    @Test
    void 내보내기() throws Exception {
        mvc.perform(get("/data/export"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(XLSX))
                .andExpect(header().string("Content-Disposition", containsString("ipmg-")))
                .andExpect(header().string("Content-Disposition", containsString(".xlsx")));
    }

    @Test
    void 엑셀아닌파일() throws Exception {
        mvc.perform(multipart("/data/import")
                        .file(new MockMultipartFile("file", "a.txt", "text/plain", "hello".getBytes()))
                        .param("mode", "ADD"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("엑셀(.xlsx) 파일을 읽을 수 없습니다")));
    }

    @Test
    void 빈파일() throws Exception {
        mvc.perform(multipart("/data/import")
                        .file(new MockMultipartFile("file", "", "application/octet-stream", new byte[0]))
                        .param("mode", "ADD"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("파일을 선택하세요")));
    }

    @Test
    void 화면에_형식안내와_옵션() throws Exception {
        mvc.perform(get("/data"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(".xlsx")))
                .andExpect(content().string(containsString("전체 교체")))
                .andExpect(content().string(containsString("/data/export")))
                .andExpect(content().string(containsString("프로토콜")));
    }
}
