package com.ipmg.search;

import com.ipmg.ip.IpRecord;
import com.ipmg.ip.IpStatus;
import com.ipmg.policy.FirewallPolicy;
import java.util.List;
import java.util.Optional;

public sealed interface SearchResult {
    enum State { EXACT, IN_RANGE, UNREGISTERED }

    /** 단일 IP 검색. status는 UNREGISTERED이면 null. containingRanges는 좁은 대역 먼저. */
    record Host(String query, String notice, State state, IpStatus status,
                Optional<IpRecord> exact, List<IpRecord> containingRanges,
                List<FirewallPolicy> policies, List<FirewallPolicy> anyPolicies) implements SearchResult {}

    /** 대역(CIDR·부분입력) 검색. records는 겹치는 기록을 숫자순으로. */
    record Range(String query, String notice, List<IpRecord> records,
                 List<FirewallPolicy> policies, List<FirewallPolicy> anyPolicies) implements SearchResult {}

    record Text(String query, List<IpRecord> records, List<FirewallPolicy> policies) implements SearchResult {}

    record Invalid(String query, String message) implements SearchResult {}

    record Empty() implements SearchResult {}
}
