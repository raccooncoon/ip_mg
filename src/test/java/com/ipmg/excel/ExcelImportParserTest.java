package com.ipmg.excel;

import static com.ipmg.excel.Wb.row;
import static org.assertj.core.api.Assertions.assertThat;

import com.ipmg.ip.IpStatus;
import com.ipmg.policy.PolicyAction;
import com.ipmg.policy.Protocol;
import org.junit.jupiter.api.Test;

class ExcelImportParserTest {
    private final ExcelImportParser parser = new ExcelImportParser();
    private static final Object[] POLICY_HEADER = row("정책명", "출발지", "목적지", "프로토콜", "포트", "동작", "설명");

    @Test void 헤더별칭과_열순서무관() {
        var in = new Wb()
                .sheet("IP", row("상태", "IP 주소", "사용자"), row("사용중", " 10.0.1.25 ", "김철수"))
                .sheet("정책", POLICY_HEADER).stream();
        var preview = parser.parse(in);
        assertThat(preview.sheetErrors()).isEmpty();
        assertThat(preview.ipRows()).hasSize(1);
        var r = preview.ipRows().get(0);
        assertThat(r.ok()).isTrue();
        assertThat(r.form().address()).isEqualTo("10.0.1.25");
        assertThat(r.form().status()).isEqualTo(IpStatus.IN_USE);
        assertThat(r.form().owner()).isEqualTo("김철수");
        assertThat(r.rowNumber()).isEqualTo(2);
        assertThat(preview.mode()).isNull();
    }

    @Test void 탭과_공백이_섞인_셀은_trim() {
        var in = new Wb()
                .sheet("IP", row("주소", "상태", "사용자"), row("\t10.0.1.25\t", " \t예약 ", "\t홍길동 \t"))
                .sheet("정책", POLICY_HEADER).stream();
        var r = parser.parse(in).ipRows().get(0);
        assertThat(r.ok()).isTrue();
        assertThat(r.form().address()).isEqualTo("10.0.1.25");
        assertThat(r.form().status()).isEqualTo(IpStatus.RESERVED);
        assertThat(r.form().owner()).isEqualTo("홍길동");
    }

    @Test void 빈행무시_숫자포트() {
        var in = new Wb()
                .sheet("IP", row("주소", "상태"))
                .sheet("정책", POLICY_HEADER,
                        row("웹", "any", "10.0.1.25", "tcp", 443, "허용", null),
                        row(null, null, null, null, null, null, null),
                        row(" ", "\t", null),
                        row()).stream();
        var preview = parser.parse(in);
        assertThat(preview.policyRows()).hasSize(1);
        var r = preview.policyRows().get(0);
        assertThat(r.ok()).isTrue();
        assertThat(r.form().ports()).isEqualTo("443");
        assertThat(r.form().source()).isEqualTo("0.0.0.0/0");
        assertThat(r.form().protocol()).isEqualTo(Protocol.TCP);
        assertThat(r.form().action()).isEqualTo(PolicyAction.ALLOW);
    }

    @Test void 알수없는상태_행오류() {
        var in = new Wb()
                .sheet("IP", row("주소", "상태"), row("10.0.1.25", "사용함"))
                .sheet("정책", POLICY_HEADER).stream();
        var r = parser.parse(in).ipRows().get(0);
        assertThat(r.ok()).isFalse();
        assertThat(r.error()).isEqualTo("알 수 없는 상태: 사용함");
        assertThat(r.rowNumber()).isEqualTo(2);
    }

    @Test void 알수없는동작과_프로토콜_행오류() {
        var in = new Wb()
                .sheet("IP", row("주소", "상태"))
                .sheet("정책", POLICY_HEADER,
                        row(null, "any", "10.0.1.1", "TCP", null, "통과", null),
                        row(null, "any", "10.0.1.2", "GRE", null, "허용", null)).stream();
        var rows = parser.parse(in).policyRows();
        assertThat(rows.get(0).error()).isEqualTo("알 수 없는 동작: 통과");
        assertThat(rows.get(1).error()).isEqualTo("알 수 없는 프로토콜: GRE");
    }

    @Test void 상태_프로토콜_동작_빈칸은_행오류() {
        var in = new Wb()
                .sheet("IP", row("주소", "상태"), row("10.0.1.25", null))
                .sheet("정책", POLICY_HEADER,
                        row(null, "any", "10.0.1.1", null, null, "허용", null),
                        row(null, "any", "10.0.1.2", "TCP", null, null, null)).stream();
        var preview = parser.parse(in);
        assertThat(preview.ipRows().get(0).error()).isEqualTo("상태 값이 비어 있습니다");
        assertThat(preview.policyRows().get(0).error()).isEqualTo("프로토콜 값이 비어 있습니다");
        assertThat(preview.policyRows().get(1).error()).isEqualTo("동작 값이 비어 있습니다");
    }

    @Test void 잘못된주소_행오류() {
        var in = new Wb()
                .sheet("IP", row("주소", "상태"), row("10.0.1.300", "예약"), row("10.0.1.26", "미사용"))
                .sheet("정책", POLICY_HEADER,
                        row(null, "any", "10.0.1.1", "TCP", "80~90", "허용", null)).stream();
        var preview = parser.parse(in);
        assertThat(preview.ipRows().get(0).ok()).isFalse();
        assertThat(preview.ipRows().get(0).error()).isNotBlank();
        assertThat(preview.ipRows().get(1).ok()).isTrue();
        assertThat(preview.ipRows().get(1).form().status()).isEqualTo(IpStatus.FREE);
        assertThat(preview.policyRows().get(0).error()).contains("포트 형식");
        assertThat(preview.okCount()).isEqualTo(1);
        assertThat(preview.errorCount()).isEqualTo(2);
    }

    @Test void 시트없음() {
        var in = new Wb().sheet("IP", row("주소", "상태")).stream();
        assertThat(parser.parse(in).sheetErrors()).containsExactly("'정책' 시트가 없습니다");
    }

    @Test void 필수열없음() {
        var in = new Wb()
                .sheet("IP", row("주소", "사용자"), row("10.0.1.25", "a"))
                .sheet("정책", row("정책명", "출발지", "목적지")).stream();
        var preview = parser.parse(in);
        assertThat(preview.sheetErrors()).containsExactly(
                "'IP' 시트에 필수 열이 없습니다: 상태",
                "'정책' 시트에 필수 열이 없습니다: 프로토콜, 동작");
        assertThat(preview.ipRows()).isEmpty();
    }
 
    @Test void 비고_2000자_초과는_행오류() {
        var in = new Wb()
                .sheet("IP", row("주소", "상태", "비고"),
                        row("10.0.1.25", "사용중", "가".repeat(2001)),
                        row("10.0.1.26", "사용중", "가".repeat(2000)))
                .sheet("정책", POLICY_HEADER).stream();
        var rows = parser.parse(in).ipRows();
        assertThat(rows.get(0).ok()).isFalse();
        assertThat(rows.get(0).error()).isEqualTo("비고는 2000자를 넘을 수 없습니다");
        assertThat(rows.get(1).ok()).isTrue();
    }

    @Test void 정책_설명_2000자_초과는_행오류() {
        var in = new Wb()
                .sheet("IP", row("주소", "상태"))
                .sheet("정책", POLICY_HEADER, row("웹", "any", "10.0.1.25", "tcp", 443, "허용", "가".repeat(2001)))
                .stream();
        var r = parser.parse(in).policyRows().get(0);
        assertThat(r.ok()).isFalse();
        assertThat(r.error()).isEqualTo("설명은 2000자를 넘을 수 없습니다");
    }
}
