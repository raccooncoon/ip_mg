package com.ipmg.search;

import static com.ipmg.ip.IpStatus.FREE;
import static com.ipmg.ip.IpStatus.IN_USE;
import static com.ipmg.ip.IpStatus.RESERVED;
import static com.ipmg.search.SearchResult.State.EXACT;
import static com.ipmg.search.SearchResult.State.IN_RANGE;
import static com.ipmg.search.SearchResult.State.UNREGISTERED;
import static org.assertj.core.api.Assertions.assertThat;

import com.ipmg.ip.IpRecord;
import com.ipmg.ip.IpRecordForm;
import com.ipmg.ip.IpRecordService;
import com.ipmg.ip.IpStatus;
import com.ipmg.policy.FirewallPolicy;
import com.ipmg.policy.FirewallPolicyForm;
import com.ipmg.policy.FirewallPolicyService;
import com.ipmg.policy.PolicyAction;
import com.ipmg.policy.Protocol;
import com.ipmg.search.SearchResult.Empty;
import com.ipmg.search.SearchResult.Host;
import com.ipmg.search.SearchResult.Invalid;
import com.ipmg.search.SearchResult.Range;
import com.ipmg.search.SearchResult.Text;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class SearchServiceTest {
    @Autowired SearchService search;
    @Autowired IpRecordService ips;
    @Autowired FirewallPolicyService policies;

    private void ip(String address, IpStatus status) {
        ip(address, status, null);
    }

    private void ip(String address, IpStatus status, String owner) {
        ips.create(new IpRecordForm(address, owner, null, status, null));
    }

    private void policy(String source, String destination) {
        policies.create(new FirewallPolicyForm(null, source, destination, Protocol.TCP, null, PolicyAction.ALLOW, null));
    }

    @Test
    void 정확일치() {
        ip("10.0.1.25", IN_USE, "김철수");
        var r = (Host) search.search("10.0.1.25");
        assertThat(r.state()).isEqualTo(EXACT);
        assertThat(r.status()).isEqualTo(IN_USE);
        assertThat(r.exact()).map(IpRecord::getOwner).contains("김철수");
        assertThat(r.notice()).isNull();
    }

    @Test
    void 대역포함_좁은대역먼저() {
        ip("10.0.0.0/16", RESERVED);
        ip("10.0.1.0/24", IN_USE);
        var r = (Host) search.search("10.0.1.77");
        assertThat(r.state()).isEqualTo(IN_RANGE);
        assertThat(r.status()).isEqualTo(IN_USE);
        assertThat(r.containingRanges()).extracting(IpRecord::getAddress)
                .containsExactly("10.0.1.0/24", "10.0.0.0/16");
    }

    @Test
    void 정확일치_FREE는_FREE() {
        ip("10.0.1.25", FREE);
        assertThat(((Host) search.search("10.0.1.25")).status()).isEqualTo(FREE);
    }

    @Test
    void 정확일치가_대역보다_우선() {
        ip("10.0.1.0/24", IN_USE);
        ip("10.0.1.25", FREE);
        var r = (Host) search.search("10.0.1.25");
        assertThat(r.state()).isEqualTo(EXACT);
        assertThat(r.status()).isEqualTo(FREE);
        assertThat(r.containingRanges()).extracting(IpRecord::getAddress).containsExactly("10.0.1.0/24");
    }

    @Test
    void 대역에_속하지_않는_주소는_미등록() {
        ip("10.0.1.0/24", IN_USE);
        ip("10.0.2.25", IN_USE);
        var r = (Host) search.search("10.0.3.25");
        assertThat(r.state()).isEqualTo(UNREGISTERED);
        assertThat(r.containingRanges()).isEmpty();
    }

    @Test
    void 미등록() {
        var r = (Host) search.search("192.168.0.1");
        assertThat(r.state()).isEqualTo(UNREGISTERED);
        assertThat(r.status()).isNull();
        assertThat(r.exact()).isEmpty();
    }

    @Test
    void 연결정책과_any정책_분리() {
        policy("10.0.1.0/24", "10.0.3.0/24");
        policy("any", "10.0.1.25");
        policy("10.9.9.9", "10.8.8.8");
        var r = (Host) search.search("10.0.1.25");
        assertThat(r.policies()).extracting(FirewallPolicy::getSource)
                .containsExactlyInAnyOrder("10.0.1.0/24", "0.0.0.0/0");
        // any→10.0.1.25 는 목적지(10.0.1.25)가 any가 아닌 쪽에서 매칭되므로 policies
        policy("any", "any");
        assertThat(((Host) search.search("10.0.1.25")).anyPolicies()).hasSize(1);
    }

    @Test
    void any가_한쪽이고_다른쪽이_안맞으면_anyPolicies() {
        policy("any", "10.8.8.8");
        policy("10.7.7.7", "any");
        var r = (Host) search.search("10.0.1.25");
        assertThat(r.policies()).isEmpty();
        assertThat(r.anyPolicies()).hasSize(2);
    }

    @Test
    void any가_아닌_쪽도_안맞으면_제외() {
        policy("10.9.9.9", "10.8.8.8");
        var r = (Host) search.search("10.0.1.25");
        assertThat(r.policies()).isEmpty();
        assertThat(r.anyPolicies()).isEmpty();
    }

    @Test
    void 목적지_매칭() {
        policy("10.9.9.9", "10.0.1.0/24");
        var r = (Host) search.search("10.0.1.25");
        assertThat(r.policies()).extracting(FirewallPolicy::getDestination).containsExactly("10.0.1.0/24");
    }

    @Test
    void 정규화된_입력은_안내문구() {
        ip("10.0.1.25", IN_USE);
        var r = (Host) search.search("010.000.001.025");
        assertThat(r.state()).isEqualTo(EXACT);
        assertThat(r.notice()).isEqualTo("10.0.1.25(으)로 해석했습니다");
    }

    @Test
    void 호스트비트가_있는_CIDR은_대역검색_안내() {
        ip("10.0.1.25", IN_USE);
        var r = (Range) search.search(" 10.0.1.7/24 ");
        assertThat(r.notice()).isEqualTo("10.0.1.0/24(으)로 해석했습니다");
        assertThat(r.records()).extracting(IpRecord::getAddress).containsExactly("10.0.1.25");
    }

    @Test
    void 부분입력은_대역검색() {
        ip("10.0.1.25", IN_USE);
        ip("10.0.2.1", IN_USE);
        var r = (Range) search.search("10.0.1.*");
        assertThat(r.notice()).isEqualTo("10.0.1.0/24(으)로 해석했습니다");
        assertThat(r.records()).extracting(IpRecord::getAddress).containsExactly("10.0.1.25");
    }

    @Test
    void 대역검색은_겹치는_기록을_숫자순으로() {
        ip("10.0.0.0/16", RESERVED);
        ip("10.0.1.25", IN_USE);
        ip("10.0.1.9", IN_USE);
        ip("10.1.0.1", IN_USE);
        var r = (Range) search.search("10.0.1.0/24");
        assertThat(r.notice()).isNull();
        assertThat(r.records()).extracting(IpRecord::getAddress)
                .containsExactly("10.0.0.0/16", "10.0.1.9", "10.0.1.25");
    }

    @Test
    void 대역검색_정책은_겹침으로_판단() {
        policy("10.0.0.0/16", "10.9.9.9");
        policy("10.0.1.64/26", "10.9.9.8");
        policy("10.0.2.0/24", "10.9.9.7");
        policy("any", "10.9.9.6");
        var r = (Range) search.search("10.0.1.0/24");
        assertThat(r.policies()).extracting(FirewallPolicy::getSource)
                .containsExactlyInAnyOrder("10.0.0.0/16", "10.0.1.64/26");
        assertThat(r.anyPolicies()).extracting(FirewallPolicy::getDestination).containsExactly("10.9.9.6");
    }

    @Test
    void 텍스트검색() {
        ip("10.0.1.25", IN_USE, "김철수");
        assertThat(((Text) search.search(" 김철 ")).records()).hasSize(1);
    }

    @Test
    void 텍스트검색_대소문자무시_정책포함() {
        ips.create(new IpRecordForm("10.0.1.25", null, "Web Server", IN_USE, null));
        policies.create(new FirewallPolicyForm("WEB 허용", "any", "10.0.1.25", Protocol.TCP, null,
                PolicyAction.ALLOW, null));
        var r = (Text) search.search("web");
        assertThat(r.records()).hasSize(1);
        assertThat(r.policies()).hasSize(1);
    }

    @Test
    void 잘못된IP() {
        assertThat(search.search("10.0.1.300")).isInstanceOf(Invalid.class);
    }

    @Test
    void 빈검색() {
        assertThat(search.search("  ")).isInstanceOf(Empty.class);
        assertThat(search.search(null)).isInstanceOf(Empty.class);
    }
 
    @Test
    void 대역_경계_주소() {
        ip("10.0.1.0/24", IN_USE);
        assertThat(((Host) search.search("10.0.1.0")).state()).isEqualTo(IN_RANGE);
        assertThat(((Host) search.search("10.0.1.255")).state()).isEqualTo(IN_RANGE);
        assertThat(((Host) search.search("10.0.2.0")).state()).isEqualTo(UNREGISTERED);
        assertThat(((Host) search.search("10.0.0.255")).state()).isEqualTo(UNREGISTERED);
    }

    @Test
    void 슬래시32는_단일IP_정확일치() {
        ip("10.0.1.25", IN_USE);
        var r = (Host) search.search("10.0.1.25/32");
        assertThat(r.state()).isEqualTo(EXACT);
        assertThat(r.notice()).isEqualTo("10.0.1.25(으)로 해석했습니다");
    }
}
