package com.ipmg.excel;

import com.ipmg.ip.IpRecordForm;
import com.ipmg.policy.FirewallPolicyForm;
import java.io.Serializable;
import java.util.List;
import java.util.stream.Stream;

public record ImportPreview(
        ImportMode mode,
        List<RowResult<IpRecordForm>> ipRows,
        List<RowResult<FirewallPolicyForm>> policyRows,
        List<String> sheetErrors) implements Serializable {

    public ImportPreview withMode(ImportMode newMode) {
        return new ImportPreview(newMode, ipRows, policyRows, sheetErrors);
    }

    public long okCount() {
        return Stream.concat(ipRows.stream().map(RowResult::ok), policyRows.stream().map(RowResult::ok))
                .filter(ok -> ok).count();
    }

    public boolean hasSheetErrors() { return !sheetErrors.isEmpty(); }

    public long errorCount() {
        return ipRows.size() + policyRows.size() - okCount() + sheetErrors.size();
    }
}
