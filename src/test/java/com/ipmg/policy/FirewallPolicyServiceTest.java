package com.ipmg.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ipmg.common.DuplicateException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class FirewallPolicyServiceTest {
    @Autowired FirewallPolicyService service;

    private static FirewallPolicyForm allow(String src, String dst, String ports) {
        return new FirewallPolicyForm(null, src, dst, Protocol.TCP, ports, PolicyAction.ALLOW, null);
    }

    @Test void any표기_정규화() { var p = service.create(allow("any", "10.0.1.25", "443")); assertThat(p.getSource()).isEqualTo("0.0.0.0/0"); assertThat(p.getDestination()).isEqualTo("10.0.1.25"); }
    @Test void 표기만다른_중복거부() { service.create(allow("any", "10.0.1.25", "80, 443"));
        assertThatThrownBy(() -> service.create(new FirewallPolicyForm("다른이름", "0.0.0.0/0", "10.0.1.25/32", Protocol.TCP, "80,443", PolicyAction.ALLOW, null))).isInstanceOf(DuplicateException.class).hasMessage("동일한 정책이 이미 있습니다"); }
    @Test void ANY_대문자도_중복거부() { service.create(allow("any", "10.0.1.25", "443"));
        assertThatThrownBy(() -> service.create(allow(" ANY ", "10.0.1.25", " 443 "))).isInstanceOf(DuplicateException.class); }
    @Test void 동작다르면_중복아님() { service.create(allow("any", "10.0.1.25", "80, 443"));
        var deny = service.create(new FirewallPolicyForm(null, "any", "10.0.1.25", Protocol.TCP, "80,443", PolicyAction.DENY, null));
        assertThat(deny.getId()).isNotNull(); assertThat(service.findAll()).hasSize(2); }
    @Test void 포트형식오류() { assertThatThrownBy(() -> service.create(allow("10.0.1.1", "10.0.1.2", "80~90"))).hasMessageContaining("포트 형식"); }
    @Test void 수정시_자기자신은_중복아님() { var a = service.create(allow("any", "10.0.1.25", "80, 443"));
        var u = service.update(a.getId(), new FirewallPolicyForm("이름추가", "0.0.0.0/0", "10.0.1.25", Protocol.TCP, "80,443", PolicyAction.ALLOW, " 설명 "));
        assertThat(u.getId()).isEqualTo(a.getId()); assertThat(u.getName()).isEqualTo("이름추가"); assertThat(u.getDescription()).isEqualTo("설명"); assertThat(service.findAll()).hasSize(1); }
    @Test void 수정으로_다른정책과_같아지면_거부() { service.create(allow("any", "10.0.1.25", "443")); var b = service.create(allow("any", "10.0.1.26", "443"));
        assertThatThrownBy(() -> service.update(b.getId(), allow("0.0.0.0/0", "10.0.1.25/32", "443"))).isInstanceOf(DuplicateException.class).hasMessage("동일한 정책이 이미 있습니다"); }
    @Test void isDuplicate_제외id() { var a = service.create(allow("any", "10.0.1.25", null)); var f = allow("ANY", "10.0.1.25", "");
        assertThat(service.isDuplicate(f, null)).isTrue(); assertThat(service.isDuplicate(f, a.getId())).isFalse(); }
    @Test void normalizePorts_공백제거_빈값null() { assertThat(FirewallPolicyService.normalizePorts(" 80 , 443-445 ")).isEqualTo("80,443-445"); assertThat(FirewallPolicyService.normalizePorts("  ")).isNull(); assertThat(FirewallPolicyService.normalizePorts(null)).isNull(); }
    @Test void id순_조회와_삭제() { var a = service.create(allow("any", "10.0.1.1", null)); var b = service.create(allow("any", "10.0.1.2", null));
        assertThat(service.findAll()).extracting(FirewallPolicy::getId).containsExactly(a.getId(), b.getId());
        service.delete(a.getId()); assertThat(service.findAll()).hasSize(1); service.deleteAll(); assertThat(service.findAll()).isEmpty(); }
}
