package com.ipmg.ip;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IpRecordRepository extends JpaRepository<IpRecord, Long> {
    Optional<IpRecord> findByAddress(String address);
}
