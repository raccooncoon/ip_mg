package com.ipmg.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class IpRangeTest {
    @Test void 단일IP() { var r = IpRange.parse(" 10.0.1.25 "); assertThat(r.text()).isEqualTo("10.0.1.25"); assertThat(r.isHost()).isTrue(); }
    @Test void 슬래시32는_단일IP로() { assertThat(IpRange.parse("10.0.1.25/32").text()).isEqualTo("10.0.1.25"); }
    @Test void 호스트비트_정규화() { var r = IpRange.parse("10.0.1.5/24"); assertThat(r.text()).isEqualTo("10.0.1.0/24"); assertThat(IpRange.wasNormalized("10.0.1.5/24", r)).isTrue(); }
    @Test void any() { assertThat(IpRange.parse("ANY").text()).isEqualTo("0.0.0.0/0"); assertThat(IpRange.parse("any").isAny()).isTrue(); }
    @Test void 앞자리0은_10진수() { assertThat(IpRange.parse("010.000.001.025").text()).isEqualTo("10.0.1.25"); }
    @Test void 포함() {
        assertThat(IpRange.parse("10.0.1.0/24").contains(IpRange.parse("10.0.1.255"))).isTrue();
        assertThat(IpRange.parse("10.0.1.0/24").contains(IpRange.parse("10.0.2.0"))).isFalse();
        assertThat(IpRange.parse("0.0.0.0/0").contains(IpRange.parse("192.168.0.1"))).isTrue();
    }
    @Test void 겹침() {
        assertThat(IpRange.parse("10.0.0.0/16").overlaps(IpRange.parse("10.0.1.0/24"))).isTrue();
        assertThat(IpRange.parse("10.0.1.0/24").overlaps(IpRange.parse("10.0.2.0/24"))).isFalse();
    }
    @Test void 잘못된입력() {
        assertThatThrownBy(() -> IpRange.parse("10.0.1.300")).isInstanceOf(InvalidIpException.class);
        assertThatThrownBy(() -> IpRange.parse("10.0.1.0/33")).isInstanceOf(InvalidIpException.class);
        assertThatThrownBy(() -> IpRange.parse("::1")).hasMessageContaining("IPv4만 지원합니다");
    }
    @Test void 부분입력() {
        assertThat(IpRange.parseQuery("10.0.1").get().text()).isEqualTo("10.0.1.0/24");
        assertThat(IpRange.parseQuery("10.0.1.*").get().text()).isEqualTo("10.0.1.0/24");
        assertThat(IpRange.parseQuery("10.0.*").get().text()).isEqualTo("10.0.0.0/16");
        assertThat(IpRange.parseQuery("김철수")).isEmpty();
        assertThatThrownBy(() -> IpRange.parseQuery("10.0.1.999")).isInstanceOf(InvalidIpException.class);
    }
    @Test void 숫자정렬() {
        var l = Stream.of("10.0.1.10", "10.0.1.9", "10.0.1.0/24").map(IpRange::parse).sorted(IpRange.NUMERIC).map(IpRange::text).toList();
        assertThat(l).containsExactly("10.0.1.0/24", "10.0.1.9", "10.0.1.10");
    }
 
    @Test void 와일드카드와_프리픽스는_함께_못쓴다() {
        assertThatThrownBy(() -> IpRange.parse("10.*.*.*/24")).isInstanceOf(InvalidIpException.class).hasMessageContaining("와일드카드와 프리픽스를 함께 쓸 수 없습니다");
        assertThatThrownBy(() -> IpRange.parse("10.0.1.*/32")).isInstanceOf(InvalidIpException.class);
        assertThatThrownBy(() -> IpRange.parse("10.0.1.1-5/24")).isInstanceOf(InvalidIpException.class);
        assertThatThrownBy(() -> IpRange.parseQuery("10.*.*.*/24")).isInstanceOf(InvalidIpException.class);
        assertThat(IpRange.parseQuery("10.0.1.*").get().text()).isEqualTo("10.0.1.0/24");
    }
}
