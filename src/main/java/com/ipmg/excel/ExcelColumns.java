package com.ipmg.excel;

import com.ipmg.ip.IpStatus;
import com.ipmg.policy.PolicyAction;
import java.util.List;
import java.util.Map;

/** 시트명·헤더 별칭·값 매핑. 엑셀 형식을 바꿀 때는 이 파일만 수정한다. */
public final class ExcelColumns {
    private ExcelColumns() {}

    public static final String IP_SHEET = "IP";
    public static final String POLICY_SHEET = "정책";

    /** name은 내보내기 표기이자 정식 이름, aliases는 가져오기에서만 인정하는 다른 표기. */
    public record Column(String name, List<String> aliases, boolean required) {
        static Column required(String name, String... aliases) { return new Column(name, List.of(aliases), true); }
        static Column optional(String name, String... aliases) { return new Column(name, List.of(aliases), false); }

        public boolean matches(String header) {
            String key = normalize(header);
            return normalize(name).equals(key) || aliases.stream().map(ExcelColumns::normalize).anyMatch(key::equals);
        }
    }

    public static final Column ADDRESS = Column.required("주소", "IP", "IP주소", "IP 주소");
    public static final Column OWNER = Column.optional("사용자");
    public static final Column PURPOSE = Column.optional("용도");
    public static final Column STATUS = Column.required("상태");
    public static final Column MEMO = Column.optional("비고");
    public static final List<Column> IP_COLUMNS = List.of(ADDRESS, OWNER, PURPOSE, STATUS, MEMO);

    public static final Column POLICY_NAME = Column.optional("정책명");
    public static final Column SOURCE = Column.required("출발지");
    public static final Column DESTINATION = Column.required("목적지");
    public static final Column PROTOCOL = Column.required("프로토콜");
    public static final Column PORTS = Column.optional("포트");
    public static final Column ACTION = Column.required("동작");
    public static final Column DESCRIPTION = Column.optional("설명");
    public static final List<Column> POLICY_COLUMNS =
            List.of(POLICY_NAME, SOURCE, DESTINATION, PROTOCOL, PORTS, ACTION, DESCRIPTION);

    /** 키는 normalize()한 표기(공백 제거라 "사용 중"과 "사용중"은 같은 키). */
    public static final Map<String, IpStatus> STATUS_VALUES = Map.of(
            normalize("사용중"), IpStatus.IN_USE, normalize("IN_USE"), IpStatus.IN_USE,
            normalize("예약"), IpStatus.RESERVED, normalize("RESERVED"), IpStatus.RESERVED,
            normalize("미사용"), IpStatus.FREE, normalize("FREE"), IpStatus.FREE);

    public static final Map<String, PolicyAction> ACTION_VALUES = Map.of(
            normalize("허용"), PolicyAction.ALLOW, normalize("ALLOW"), PolicyAction.ALLOW, normalize("PERMIT"), PolicyAction.ALLOW,
            normalize("차단"), PolicyAction.DENY, normalize("DENY"), PolicyAction.DENY, normalize("DROP"), PolicyAction.DENY);

    /** 공백(탭 포함)을 모두 제거하고 소문자로 바꿔 비교용 키를 만든다. */
    public static String normalize(String s) {
        return s == null ? "" : s.replaceAll("\\s+", "").toLowerCase(java.util.Locale.ROOT);
    }
}
