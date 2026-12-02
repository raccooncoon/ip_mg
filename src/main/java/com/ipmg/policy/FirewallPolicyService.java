package com.ipmg.policy;

import com.ipmg.common.DuplicateException;
import com.ipmg.common.IpRange;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class FirewallPolicyService {
    private static final Pattern PORTS = Pattern.compile("^\\d{1,5}(-\\d{1,5})?(,\\d{1,5}(-\\d{1,5})?)*$");

    private final FirewallPolicyRepository repository;

    public FirewallPolicyService(FirewallPolicyRepository repository) { this.repository = repository; }

    @Transactional(readOnly = true)
    public List<FirewallPolicy> findAll() { return repository.findAll(Sort.by("id")); }

    @Transactional(readOnly = true)
    public Optional<FirewallPolicy> findById(Long id) { return repository.findById(id); }

    public FirewallPolicy create(FirewallPolicyForm form) {
        Normalized n = normalize(form);
        if (existsDuplicate(n, null)) throw duplicate();
        FirewallPolicy policy = new FirewallPolicy();
        apply(policy, n, form);
        return repository.saveAndFlush(policy);
    }

    public FirewallPolicy update(Long id, FirewallPolicyForm form) {
        FirewallPolicy policy = repository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("존재하지 않는 정책입니다: " + id));
        Normalized n = normalize(form);
        // 엔티티를 변경하기 전에 확인해야 자동 flush 이후 중복 오류 처리가 꼬이지 않는다.
        if (existsDuplicate(n, id)) throw duplicate();
        apply(policy, n, form);
        return repository.saveAndFlush(policy);
    }

    public void delete(Long id) { repository.deleteById(id); }

    public void deleteAll() { repository.deleteAllInBatch(); }

    /** 정규화한 출발지·목적지·프로토콜·포트·동작이 같은 다른 정책이 있으면 true. */
    @Transactional(readOnly = true)
    public boolean isDuplicate(FirewallPolicyForm form, Long excludeId) {
        return existsDuplicate(normalize(form), excludeId);
    }

    /** 공백을 제거해 포트 표기를 통일한다. 비어 있으면 null, 형식이 틀리면 IllegalArgumentException. */
    public static String normalizePorts(String raw) {
        if (raw == null) return null;
        String s = raw.replaceAll("\\s+", "");
        if (s.isEmpty()) return null;
        if (!PORTS.matcher(s).matches()) throw new IllegalArgumentException("포트 형식이 잘못되었습니다: " + raw.trim());
        return s;
    }

    private record Normalized(String source, String destination, Protocol protocol, String ports, PolicyAction action) {}

    private static Normalized normalize(FirewallPolicyForm form) {
        return new Normalized(IpRange.parse(form.source()).text(), IpRange.parse(form.destination()).text(),
                form.protocol(), normalizePorts(form.ports()), form.action());
    }

    private boolean existsDuplicate(Normalized n, Long excludeId) {
        return findAll().stream()
                .filter(p -> !Objects.equals(p.getId(), excludeId))
                .anyMatch(p -> p.getSource().equals(n.source())
                        && p.getDestination().equals(n.destination())
                        && p.getProtocol() == n.protocol()
                        && Objects.equals(p.getPorts(), n.ports())
                        && p.getAction() == n.action());
    }

    private static DuplicateException duplicate() {
        return new DuplicateException("동일한 정책이 이미 있습니다");
    }

    private static void apply(FirewallPolicy policy, Normalized n, FirewallPolicyForm form) {
        policy.setName(clean(form.name()));
        policy.setSource(n.source());
        policy.setDestination(n.destination());
        policy.setProtocol(n.protocol());
        policy.setPorts(n.ports());
        policy.setAction(n.action());
        policy.setDescription(clean(form.description()));
    }

    private static String clean(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
