package com.ipmg.ip;

import com.ipmg.common.FieldLimits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.Serializable;

public record IpRecordForm(
        @NotBlank(message = "주소를 입력하세요") String address,
        @Size(max = FieldLimits.SHORT, message = "사용자는 {max}자 이하로 입력하세요") String owner,
        @Size(max = FieldLimits.SHORT, message = "용도는 {max}자 이하로 입력하세요") String purpose,
        @NotNull(message = "상태를 선택하세요") IpStatus status,
        @Size(max = FieldLimits.LONG, message = "비고는 {max}자 이하로 입력하세요") String memo) implements Serializable {

    public static IpRecordForm from(IpRecord r) {
        return new IpRecordForm(r.getAddress(), r.getOwner(), r.getPurpose(), r.getStatus(), r.getMemo());
    }
}
