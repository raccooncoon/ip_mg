package com.ipmg.policy;

import com.ipmg.common.FieldLimits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.Serializable;

public record FirewallPolicyForm(
        @Size(max = FieldLimits.SHORT, message = "이름은 {max}자 이하로 입력하세요") String name,
        @NotBlank(message = "출발지를 입력하세요") String source,
        @NotBlank(message = "목적지를 입력하세요") String destination,
        @NotNull Protocol protocol,
        String ports,
        @NotNull PolicyAction action,
        @Size(max = FieldLimits.LONG, message = "설명은 {max}자 이하로 입력하세요") String description) implements Serializable {

    public static FirewallPolicyForm from(FirewallPolicy p) {
        return new FirewallPolicyForm(p.getName(), p.getSource(), p.getDestination(), p.getProtocol(),
                p.getPorts(), p.getAction(), p.getDescription());
    }
}
