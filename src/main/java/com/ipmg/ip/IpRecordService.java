package com.ipmg.ip;

import com.ipmg.common.DuplicateException;
import com.ipmg.common.IpRange;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class IpRecordService {
    private final IpRecordRepository repository;

    public IpRecordService(IpRecordRepository repository) { this.repository = repository; }

    @Transactional(readOnly = true)
    public List<IpRecord> findAllSorted() {
        return repository.findAll().stream()
                .sorted(java.util.Comparator.comparing(IpRecord::range, IpRange.NUMERIC))
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<IpRecord> findById(Long id) { return repository.findById(id); }

    @Transactional(readOnly = true)
    public boolean existsAddress(String normalized) { return repository.findByAddress(normalized).isPresent(); }

    public IpRecord create(IpRecordForm form) {
        String address = IpRange.parse(form.address()).text();
        if (existsAddress(address)) throw duplicate(address);
        IpRecord record = new IpRecord();
        apply(record, address, form);
        return repository.saveAndFlush(record);
    }

    public IpRecord update(Long id, IpRecordForm form) {
        IpRecord record = repository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("존재하지 않는 기록입니다: " + id));
        String address = IpRange.parse(form.address()).text();
        // 엔티티를 변경하기 전에 확인해야 자동 flush가 DB 제약 위반(500)으로 번지지 않는다.
        Optional<IpRecord> other = repository.findByAddress(address);
        if (other.isPresent() && !other.get().getId().equals(id)) throw duplicate(address);
        apply(record, address, form);
        return repository.saveAndFlush(record);
    }

    public void delete(Long id) { repository.deleteById(id); }

    public void deleteAll() { repository.deleteAllInBatch(); }

    private static DuplicateException duplicate(String address) {
        return new DuplicateException("이미 등록된 주소입니다: " + address);
    }

    private static void apply(IpRecord record, String address, IpRecordForm form) {
        record.setAddress(address);
        record.setOwner(clean(form.owner()));
        record.setPurpose(clean(form.purpose()));
        record.setStatus(form.status());
        record.setMemo(clean(form.memo()));
    }

    private static String clean(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
