package com.ipmg.ip;

public enum IpStatus {
    IN_USE("사용 중"), RESERVED("예약"), FREE("미사용");

    private final String label;

    IpStatus(String label) { this.label = label; }

    public String label() { return label; }
}
