package com.ipmg.policy;

public enum PolicyAction {
    ALLOW("허용"), DENY("차단");

    private final String label;

    PolicyAction(String label) { this.label = label; }

    public String label() { return label; }
}
