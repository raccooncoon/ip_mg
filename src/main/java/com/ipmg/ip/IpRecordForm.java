package com.ipmg.ip;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.io.Serializable;

public record IpRecordForm(
        @NotBlank(message = "주소를 입력하세요") String address,
        String owner,
        String purpose,
        @NotNull(message = "상태를 선택하세요") IpStatus status,
        String memo) implements Serializable {

    public static IpRecordForm from(IpRecord r) {
        return new IpRecordForm(r.getAddress(), r.getOwner(), r.getPurpose(), r.getStatus(), r.getMemo());
    }
}
