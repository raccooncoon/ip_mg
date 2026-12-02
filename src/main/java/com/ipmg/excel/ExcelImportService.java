package com.ipmg.excel;

import com.ipmg.ip.IpRecordForm;
import com.ipmg.ip.IpRecordService;
import com.ipmg.policy.FirewallPolicyForm;
import com.ipmg.policy.FirewallPolicyService;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ExcelImportService {
    private final ExcelImportParser parser;
    private final IpRecordService ipService;
    private final FirewallPolicyService policyService;

    public ExcelImportService(ExcelImportParser parser, IpRecordService ipService, FirewallPolicyService policyService) {
        this.parser = parser;
        this.ipService = ipService;
        this.policyService = policyService;
    }

    /** 파싱 결과에 파일 내 중복과 (ADD 모드면) DB 중복 오류를 더한다. */
    @Transactional(readOnly = true)
    public ImportPreview preview(InputStream in, ImportMode mode) {
        ImportPreview parsed = parser.parse(in).withMode(mode);
        boolean checkDb = mode == ImportMode.ADD;
        return new ImportPreview(mode,
                markDuplicates(parsed.ipRows(), IpRecordForm::address,
                        checkDb ? f -> ipService.existsAddress(f.address()) : f -> false,
                        f -> "이미 등록된 주소입니다: " + f.address()),
                markDuplicates(parsed.policyRows(), ExcelImportService::policyKey,
                        checkDb ? f -> policyService.isDuplicate(f, null) : f -> false,
                        f -> "동일한 정책이 이미 있습니다"),
                parsed.sheetErrors());
    }

    /** 정상 행만 저장한다. REPLACE면 먼저 정책·IP를 모두 지운다. 예외가 나면 전체 롤백. */
    @Transactional
    public ImportSummary apply(ImportPreview preview) {
        if (preview.mode() == null) throw new IllegalStateException("가져오기 모드가 지정되지 않았습니다");
        if (preview.mode() == ImportMode.REPLACE && preview.hasSheetErrors()) {
            throw new IllegalStateException("시트 오류가 있어 전체 교체를 진행할 수 없습니다");
        }
        if (preview.mode() == ImportMode.REPLACE) {
            policyService.deleteAll();
            ipService.deleteAll();
        }
        int ips = 0;
        for (RowResult<IpRecordForm> row : preview.ipRows()) {
            if (!row.ok()) continue;
            ipService.create(row.form());
            ips++;
        }
        int policies = 0;
        for (RowResult<FirewallPolicyForm> row : preview.policyRows()) {
            if (!row.ok()) continue;
            policyService.create(row.form());
            policies++;
        }
        return new ImportSummary(ips, policies);
    }

    /** 입력 순서대로 훑으며 이미 나온 키는 "파일 안에서 중복", 그 외 DB 중복은 dbMessage로 표시한다. */
    private static <T extends java.io.Serializable> List<RowResult<T>> markDuplicates(
            List<RowResult<T>> rows, Function<T, String> key, Predicate<T> existsInDb, Function<T, String> dbMessage) {
        Map<String, Integer> firstSeen = new HashMap<>();
        return rows.stream().map(row -> {
            if (!row.ok()) return row;
            Integer first = firstSeen.putIfAbsent(key.apply(row.form()), row.rowNumber());
            if (first != null) return row.withError("파일 안에서 중복: " + first + "행");
            if (existsInDb.test(row.form())) return row.withError(dbMessage.apply(row.form()));
            return row;
        }).collect(Collectors.toList());
    }

    /** 파서가 주소를 정규화해 두었으므로 필드를 그대로 이어 붙여 키로 쓴다. 정책명·설명은 중복 판단에서 제외. */
    private static String policyKey(FirewallPolicyForm f) {
        return String.join("|", f.source(), f.destination(), f.protocol().name(),
                String.valueOf(f.ports()), f.action().name());
    }
}
