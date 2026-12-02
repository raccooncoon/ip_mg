package com.ipmg.search;

import com.ipmg.common.InvalidIpException;
import com.ipmg.common.IpRange;
import com.ipmg.ip.IpRecord;
import com.ipmg.ip.IpRecordService;
import com.ipmg.ip.IpStatus;
import com.ipmg.policy.FirewallPolicy;
import com.ipmg.policy.FirewallPolicyService;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** "이 IP가 사용 중인가?" 판단. DB 범위 쿼리 없이 전체 기록을 메모리에서 필터링한다. */
@Service
@Transactional(readOnly = true)
public class SearchService {
    private final IpRecordService ipRecords;
    private final FirewallPolicyService policies;

    public SearchService(IpRecordService ipRecords, FirewallPolicyService policies) {
        this.ipRecords = ipRecords;
        this.policies = policies;
    }

    public SearchResult search(String query) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) {
            return new SearchResult.Empty();
        }
        Optional<IpRange> parsed;
        try {
            parsed = IpRange.parseQuery(q);
        } catch (InvalidIpException e) {
            return new SearchResult.Invalid(q, e.getMessage());
        }
        if (parsed.isEmpty()) {
            return textSearch(q);
        }
        IpRange range = parsed.get();
        String notice = IpRange.wasNormalized(q, range) ? range.text() + "(으)로 해석했습니다" : null;
        return range.isHost() ? hostSearch(q, notice, range) : rangeSearch(q, notice, range);
    }

    private SearchResult hostSearch(String q, String notice, IpRange host) {
        List<IpRecord> all = ipRecords.findAllSorted();
        Optional<IpRecord> exact = all.stream().filter(r -> r.range().isHost() && r.range().start() == host.start()).findFirst();
        List<IpRecord> containing = all.stream()
                .filter(r -> !r.range().isHost() && r.range().contains(host))
                .sorted(Comparator.comparingInt((IpRecord r) -> r.range().prefixLength()).reversed())
                .toList();

        SearchResult.State state;
        IpStatus status;
        if (exact.isPresent()) {
            state = SearchResult.State.EXACT;
            status = exact.get().getStatus();
        } else if (!containing.isEmpty()) {
            state = SearchResult.State.IN_RANGE;
            status = containing.get(0).getStatus();
        } else {
            state = SearchResult.State.UNREGISTERED;
            status = null;
        }
        List<FirewallPolicy> allPolicies = policies.findAll();
        return new SearchResult.Host(q, notice, state, status, exact, containing,
                matched(allPolicies, host), anyOnly(allPolicies, host));
    }

    private SearchResult rangeSearch(String q, String notice, IpRange range) {
        List<IpRecord> records = ipRecords.findAllSorted().stream()
                .filter(r -> r.range().overlaps(range))
                .toList();
        List<FirewallPolicy> all = policies.findAll();
        return new SearchResult.Range(q, notice, records, matched(all, range), anyOnly(all, range));
    }

    private SearchResult textSearch(String q) {
        String needle = q.toLowerCase(Locale.ROOT);
        List<IpRecord> records = ipRecords.findAllSorted().stream()
                .filter(r -> containsText(needle, r.getAddress(), r.getOwner(), r.getPurpose(), r.getMemo()))
                .toList();
        List<FirewallPolicy> found = policies.findAll().stream()
                .filter(p -> containsText(needle, p.getName(), p.getDescription()))
                .toList();
        return new SearchResult.Text(q, records, found);
    }

    private static boolean containsText(String needle, String... fields) {
        for (String f : fields) {
            if (f != null && f.toLowerCase(Locale.ROOT).contains(needle)) {
                return true;
            }
        }
        return false;
    }

    /** any가 아닌 쪽(출발지/목적지)이 query와 겹치는 정책. */
    private static List<FirewallPolicy> matched(List<FirewallPolicy> all, IpRange query) {
        return all.stream().filter(p -> isMatched(p, query)).toList();
    }

    /** 연결 정책이 아니면서 출발지/목적지 중 하나가 any인 정책. */
    private static List<FirewallPolicy> anyOnly(List<FirewallPolicy> all, IpRange query) {
        return all.stream()
                .filter(p -> !isMatched(p, query))
                .filter(p -> p.sourceRange().isAny() || p.destinationRange().isAny())
                .toList();
    }

    private static boolean isMatched(FirewallPolicy p, IpRange query) {
        IpRange src = p.sourceRange();
        IpRange dst = p.destinationRange();
        return (!src.isAny() && src.overlaps(query)) || (!dst.isAny() && dst.overlaps(query));
    }
}
