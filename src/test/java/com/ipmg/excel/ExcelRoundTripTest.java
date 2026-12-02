package com.ipmg.excel;

import static org.assertj.core.api.Assertions.assertThat;

import com.ipmg.ip.IpRecord;
import com.ipmg.ip.IpRecordForm;
import com.ipmg.ip.IpRecordService;
import com.ipmg.ip.IpStatus;
import com.ipmg.policy.FirewallPolicy;
import com.ipmg.policy.FirewallPolicyForm;
import com.ipmg.policy.FirewallPolicyService;
import com.ipmg.policy.PolicyAction;
import com.ipmg.policy.Protocol;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class ExcelRoundTripTest {
    @Autowired ExcelExportService exporter;
    @Autowired ExcelImportService importer;
    @Autowired IpRecordService ips;
    @Autowired FirewallPolicyService policies;

    private record IpView(String address, String owner, String purpose, IpStatus status, String memo) {
        static IpView of(IpRecord r) { return new IpView(r.getAddress(), r.getOwner(), r.getPurpose(), r.getStatus(), r.getMemo()); }
    }

    private record PolicyView(String name, String src, String dst, Protocol proto, String ports, PolicyAction action, String desc) {
        static PolicyView of(FirewallPolicy p) {
            return new PolicyView(p.getName(), p.getSource(), p.getDestination(), p.getProtocol(), p.getPorts(), p.getAction(), p.getDescription());
        }
    }

    @Test void 내보내고_REPLACE로_가져오면_동일() throws Exception {
        ips.create(new IpRecordForm("10.0.1.0/24", "네트워크팀", "서버 대역", IpStatus.RESERVED, "메모"));
        ips.create(new IpRecordForm("10.0.1.25", "김철수", null, IpStatus.IN_USE, null));
        policies.create(new FirewallPolicyForm("웹", "any", "10.0.1.25", Protocol.TCP, "80,443", PolicyAction.ALLOW, "웹 허용"));
        policies.create(new FirewallPolicyForm(null, "10.0.1.0/24", "any", Protocol.ANY, null, PolicyAction.DENY, null));

        List<IpView> ipsBefore = ips.findAllSorted().stream().map(IpView::of).toList();
        List<PolicyView> polBefore = policies.findAll().stream().map(PolicyView::of).toList();

        var out = new ByteArrayOutputStream();
        exporter.export(out);

        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(out.toByteArray()))) {
            var ipSheet = wb.getSheet("IP");
            assertThat(ipSheet.getRow(0).getCell(0).getStringCellValue()).isEqualTo("주소");
            var polSheet = wb.getSheet("정책");
            assertThat(polSheet.getRow(1).getCell(1).getStringCellValue()).isEqualTo("any");
            assertThat(polSheet.getRow(1).getCell(5).getStringCellValue()).isEqualTo("허용");
            assertThat(ipSheet.getRow(1).getCell(3).getStringCellValue()).isEqualTo("예약");
        }

        policies.deleteAll();
        ips.deleteAll();

        var preview = importer.preview(new ByteArrayInputStream(out.toByteArray()), ImportMode.REPLACE);
        assertThat(preview.sheetErrors()).isEmpty();
        assertThat(preview.errorCount()).isZero();
        var summary = importer.apply(preview);
        assertThat(summary).isEqualTo(new ImportSummary(2, 2));

        assertThat(ips.findAllSorted().stream().map(IpView::of).toList()).isEqualTo(ipsBefore);
        assertThat(policies.findAll().stream().map(PolicyView::of).toList()).isEqualTo(polBefore);
    }
}
