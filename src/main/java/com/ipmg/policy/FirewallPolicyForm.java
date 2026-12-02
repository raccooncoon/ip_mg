package com.ipmg.policy;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.io.Serializable;

public record FirewallPolicyForm(
        String name,
        @NotBlank(message = "출발지를 입력하세요") String source,
        @NotBlank(message = "목적지를 입력하세요") String destination,
        @NotNull Protocol protocol,
        String ports,
        @NotNull PolicyAction action,
        String description) implements Serializable {

    public static FirewallPolicyForm from(FirewallPolicy p) {
        return new FirewallPolicyForm(p.getName(), p.getSource(), p.getDestination(), p.getProtocol(),
                p.getPorts(), p.getAction(), p.getDescription());
    }
}
