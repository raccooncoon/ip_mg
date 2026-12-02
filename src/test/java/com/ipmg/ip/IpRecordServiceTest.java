package com.ipmg.ip;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ipmg.common.DuplicateException;
import com.ipmg.common.InvalidIpException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class IpRecordServiceTest {
    @Autowired IpRecordService service;

    private static IpRecordForm form(String addr) { return new IpRecordForm(addr, "u", "p", IpStatus.IN_USE, null); }

    @Test void 등록시_정규화저장() { var r = service.create(new IpRecordForm(" 10.0.1.5/24 ", "인프라팀", "서버 대역", IpStatus.IN_USE, null)); assertThat(r.getAddress()).isEqualTo("10.0.1.0/24"); }
    @Test void 중복등록_거부() { service.create(form("10.0.1.25")); assertThatThrownBy(() -> service.create(form("10.0.1.25/32"))).isInstanceOf(DuplicateException.class).hasMessage("이미 등록된 주소입니다: 10.0.1.25"); }
    @Test void 수정으로_중복되면_거부() { service.create(form("10.0.1.25")); var b = service.create(form("10.0.1.26"));
        assertThatThrownBy(() -> service.update(b.getId(), form("10.0.1.25"))).isInstanceOf(DuplicateException.class).hasMessage("이미 등록된 주소입니다: 10.0.1.25"); }
    @Test void 자기자신_주소유지_수정허용() { var a = service.create(form("10.0.1.25")); assertThat(service.update(a.getId(), new IpRecordForm("10.0.1.25", "새사용자", null, IpStatus.RESERVED, null)).getOwner()).isEqualTo("새사용자"); }
    @Test void 숫자순정렬() { service.create(form("10.0.1.10")); service.create(form("10.0.1.9")); assertThat(service.findAllSorted()).extracting(IpRecord::getAddress).containsExactly("10.0.1.9", "10.0.1.10"); }
    @Test void 잘못된주소() { assertThatThrownBy(() -> service.create(form("10.0.1.300"))).isInstanceOf(InvalidIpException.class); }
    @Test void 문자열_trim_빈값은_null() { var r = service.create(new IpRecordForm("10.0.1.7", "  팀  ", "   ", IpStatus.FREE, "")); assertThat(r.getOwner()).isEqualTo("팀"); assertThat(r.getPurpose()).isNull(); assertThat(r.getMemo()).isNull(); }
    @Test void 삭제와_전체삭제() { var a = service.create(form("10.0.1.1")); service.create(form("10.0.1.2")); service.delete(a.getId()); assertThat(service.findAllSorted()).hasSize(1); assertThat(service.existsAddress("10.0.1.2")).isTrue(); service.deleteAll(); assertThat(service.findAllSorted()).isEmpty(); }
}
