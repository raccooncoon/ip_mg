package com.ipmg.ip;

import com.ipmg.common.FieldLimits;
import com.ipmg.common.IpRange;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
public class IpRecord {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true, nullable = false)
    private String address;

    @Column(length = FieldLimits.SHORT)
    private String owner;

    @Column(length = FieldLimits.SHORT)
    private String purpose;

    @Enumerated(EnumType.STRING)
    private IpStatus status;

    @Column(length = FieldLimits.LONG)
    private String memo;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() { createdAt = updatedAt = LocalDateTime.now(); }

    @PreUpdate
    void onUpdate() { updatedAt = LocalDateTime.now(); }

    public IpRange range() { return IpRange.parse(address); }

    public Long getId() { return id; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public String getOwner() { return owner; }
    public void setOwner(String owner) { this.owner = owner; }
    public String getPurpose() { return purpose; }
    public void setPurpose(String purpose) { this.purpose = purpose; }
    public IpStatus getStatus() { return status; }
    public void setStatus(IpStatus status) { this.status = status; }
    public String getMemo() { return memo; }
    public void setMemo(String memo) { this.memo = memo; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
