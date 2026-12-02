package com.ipmg.policy;

import com.ipmg.common.FieldLimits;
import com.ipmg.common.IpRange;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
public class FirewallPolicy {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = FieldLimits.SHORT)
    private String name;

    @Column(nullable = false)
    private String source;

    @Column(nullable = false)
    private String destination;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Protocol protocol;

    private String ports;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PolicyAction action;

    @Column(length = FieldLimits.LONG)
    private String description;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() { createdAt = updatedAt = LocalDateTime.now(); }

    @PreUpdate
    void onUpdate() { updatedAt = LocalDateTime.now(); }

    public IpRange sourceRange() { return IpRange.parse(source); }
    public IpRange destinationRange() { return IpRange.parse(destination); }

    public Long getId() { return id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public String getDestination() { return destination; }
    public void setDestination(String destination) { this.destination = destination; }
    public Protocol getProtocol() { return protocol; }
    public void setProtocol(Protocol protocol) { this.protocol = protocol; }
    public String getPorts() { return ports; }
    public void setPorts(String ports) { this.ports = ports; }
    public PolicyAction getAction() { return action; }
    public void setAction(PolicyAction action) { this.action = action; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
}
