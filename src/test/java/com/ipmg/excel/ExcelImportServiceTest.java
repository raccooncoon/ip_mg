package com.ipmg.excel;

import static com.ipmg.excel.Wb.row;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ipmg.ip.IpRecord;
import com.ipmg.ip.IpRecordForm;
import com.ipmg.ip.IpRecordService;
import com.ipmg.ip.IpStatus;
import com.ipmg.policy.FirewallPolicyForm;
import com.ipmg.policy.FirewallPolicyService;
import com.ipmg.policy.PolicyAction;
import com.ipmg.policy.Protocol;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class ExcelImportServiceTest {
    @Autowired ExcelImportService service;
    @Autowired IpRecordService ips;
    @Autowired FirewallPolicyService policies;

    private static final Object[] POLICY_HEADER = row("정책명", "출발지", "목적지", "프로토콜", "포트", "동작", "설명");

    private static IpRecordForm ip(String addr) { return new IpRecordForm(addr, null, null, IpStatus.IN_USE, null); }

    private static java.io.InputStream ipFile(Object[]... rows) {
        Object[][] all = new Object[rows.length + 1][];
        all[0] = row("주소", "상태");
        System.arraycopy(rows, 0, all, 1, rows.length);
        return new Wb().sheet("IP", all).sheet("정책", POLICY_HEADER).stream();
    }

    @Test void ADD_DB중복은_오류표시() {
        ips.create(ip("10.0.1.25"));
        var p = service.preview(ipFile(row("10.0.1.25", "예약"), row("10.0.1.26", "예약")), ImportMode.ADD);
        assertThat(p.ipRows().get(0).error()).isEqualTo("이미 등록된 주소입니다: 10.0.1.25");
        assertThat(p.ipRows().get(1).ok()).isTrue();
        assertThat(p.mode()).isEqualTo(ImportMode.ADD);
    }

    @Test void ADD_정책_DB중복은_오류표시() {
        policies.create(new FirewallPolicyForm(null, "any", "10.0.1.25", Protocol.TCP, "443", PolicyAction.ALLOW, null));
        var in = new Wb().sheet("IP", row("주소", "상태"))
                .sheet("정책", POLICY_HEADER, row(null, "ANY", "10.0.1.25", "tcp", 443, "허용", null)).stream();
        assertThat(service.preview(in, ImportMode.ADD).policyRows().get(0).error()).isEqualTo("동일한 정책이 이미 있습니다");
    }

    @Test void 파일내중복() {
        var p = service.preview(ipFile(row("10.0.1.25", "예약"), row("10.0.1.25/32", "예약")), ImportMode.REPLACE);
        assertThat(p.ipRows().get(0).ok()).isTrue();
        assertThat(p.ipRows().get(1).error()).isEqualTo("파일 안에서 중복: 2행");
    }

    @Test void 파일내_정책중복은_표기가_달라도_감지() {
        var in = new Wb().sheet("IP", row("주소", "상태"))
                .sheet("정책", POLICY_HEADER,
                        row(null, "any", "10.0.1.25", "TCP", 443, "허용", null),
                        row("다른이름", "0.0.0.0/0", "10.0.1.25/32", "tcp", "443", "ALLOW", null)).stream();
        var p = service.preview(in, ImportMode.REPLACE);
        assertThat(p.policyRows().get(1).error()).isEqualTo("파일 안에서 중복: 2행");
    }

    @Test void REPLACE는_DB중복검사_안함() {
        ips.create(ip("10.0.1.25"));
        var p = service.preview(ipFile(row("10.0.1.25", "예약")), ImportMode.REPLACE);
        assertThat(p.ipRows().get(0).ok()).isTrue();
    }

    @Test void REPLACE_기존삭제후저장() {
        ips.create(ip("10.9.9.9"));
        policies.create(new FirewallPolicyForm(null, "any", "10.9.9.9", Protocol.ANY, null, PolicyAction.DENY, null));
        var p = service.preview(ipFile(row("10.0.1.25", "예약")), ImportMode.REPLACE);
        var summary = service.apply(p);
        assertThat(summary).isEqualTo(new ImportSummary(1, 0));
        assertThat(ips.findAllSorted()).extracting(IpRecord::getAddress).containsExactly("10.0.1.25");
        assertThat(policies.findAll()).isEmpty();
    }

    @Test void ADD는_기존유지() {
        ips.create(ip("10.9.9.9"));
        service.apply(service.preview(ipFile(row("10.0.1.25", "예약")), ImportMode.ADD));
        assertThat(ips.findAllSorted()).extracting(IpRecord::getAddress).containsExactly("10.0.1.25", "10.9.9.9");
    }

    @Test void apply는_ok행만저장하고_주소는_정규화() {
        var in = new Wb()
                .sheet("IP", row("주소", "상태"), row("010.000.001.025", "예약"), row("10.0.1.26", "미사용"), row("10.0.1.27", "사용함"))
                .sheet("정책", POLICY_HEADER, row(null, "any", "10.0.1.25", "TCP", 443, "허용", null)).stream();
        var summary = service.apply(service.preview(in, ImportMode.ADD));
        assertThat(summary).isEqualTo(new ImportSummary(2, 1));
        assertThat(ips.findAllSorted()).extracting(IpRecord::getAddress).containsExactly("10.0.1.25", "10.0.1.26");
        assertThat(policies.findAll()).singleElement().satisfies(x -> assertThat(x.getSource()).isEqualTo("0.0.0.0/0"));
    }

    @Test void apply중_예외면_예외전파() {
        // 미리보기 이후 같은 주소가 DB에 생기면 create가 DuplicateException을 던진다(트랜잭션 롤백 대상).
        var p = service.preview(ipFile(row("10.0.1.25", "예약")), ImportMode.ADD);
        ips.create(ip("10.0.1.25"));
        assertThatThrownBy(() -> service.apply(p)).isInstanceOf(com.ipmg.common.DuplicateException.class);
    }

    @Test void 미리보기는_직렬화_가능() throws Exception {
        var p = service.preview(ipFile(row("10.0.1.25", "예약"), row("x", "예약")), ImportMode.ADD);
        var bytes = new ByteArrayOutputStream();
        try (var o = new ObjectOutputStream(bytes)) { o.writeObject(p); }
        try (var i = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            assertThat(i.readObject()).isEqualTo(p);
        }
    }

    @Test void REPLACE_시트오류면_삭제없이_거부() {
        ips.create(ip("10.9.9.9"));
        policies.create(new FirewallPolicyForm(null, "any", "10.9.9.9", Protocol.ANY, null, PolicyAction.DENY, null));
        var in = new Wb().sheet("IP", row("주소", "상태"), row("10.0.1.25", "예약")).stream();
        var p = service.preview(in, ImportMode.REPLACE);
        assertThat(p.hasSheetErrors()).isTrue();
        assertThat(p.errorCount()).isEqualTo(1);
        assertThatThrownBy(() -> service.apply(p)).isInstanceOf(IllegalStateException.class)
                .hasMessage("시트 오류가 있어 전체 교체를 진행할 수 없습니다");
        assertThat(ips.findAllSorted()).extracting(IpRecord::getAddress).containsExactly("10.9.9.9");
        assertThat(policies.findAll()).hasSize(1);
    }

    @Test void ADD는_시트오류여도_읽은시트_저장() {
        var in = new Wb().sheet("IP", row("주소", "상태"), row("10.0.1.25", "예약")).stream();
        assertThat(service.apply(service.preview(in, ImportMode.ADD))).isEqualTo(new ImportSummary(1, 0));
    }

    @Test void 모드없으면_거부() {
        var p = new ExcelImportParser().parse(ipFile(row("10.0.1.25", "예약")));
        assertThatThrownBy(() -> service.apply(p)).isInstanceOf(IllegalStateException.class)
                .hasMessage("가져오기 모드가 지정되지 않았습니다");
    }

    @Test void failed_null메시지도_오류() {
        var r = RowResult.<IpRecordForm>failed("IP", 2, null);
        assertThat(r.ok()).isFalse();
        assertThat(r.error()).isEqualTo("행을 해석할 수 없습니다");
    }
}
