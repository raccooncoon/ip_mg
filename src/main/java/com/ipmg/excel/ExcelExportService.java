package com.ipmg.excel;

import static com.ipmg.excel.ExcelColumns.*;
import com.ipmg.excel.ExcelColumns.Column;

import com.ipmg.ip.IpRecord;
import com.ipmg.ip.IpRecordService;
import com.ipmg.policy.FirewallPolicy;
import com.ipmg.policy.FirewallPolicyService;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.stream.IntStream;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ExcelExportService {
    private final IpRecordService ipService;
    private final FirewallPolicyService policyService;

    public ExcelExportService(IpRecordService ipService, FirewallPolicyService policyService) {
        this.ipService = ipService;
        this.policyService = policyService;
    }

    @Transactional(readOnly = true)
    public void export(OutputStream out) {
        try (Workbook wb = new XSSFWorkbook()) {
            write(wb.createSheet(IP_SHEET), IP_COLUMNS,
                    ipService.findAllSorted().stream().map(ExcelExportService::ipRow).toList());
            write(wb.createSheet(POLICY_SHEET), POLICY_COLUMNS,
                    policyService.findAll().stream().map(ExcelExportService::policyRow).toList());
            wb.write(out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<String> ipRow(IpRecord r) {
        return List.of(r.getAddress(), nz(r.getOwner()), nz(r.getPurpose()), r.getStatus().label(), nz(r.getMemo()));
    }

    private static List<String> policyRow(FirewallPolicy p) {
        return List.of(nz(p.getName()), display(p.getSource()), display(p.getDestination()), p.getProtocol().name(),
                nz(p.getPorts()), p.getAction().label(), nz(p.getDescription()));
    }

    private static String display(String address) { return "0.0.0.0/0".equals(address) ? "any" : address; }

    private static String nz(String s) { return s == null ? "" : s; }

    private static void write(Sheet sheet, List<Column> columns, List<List<String>> rows) {
        Row header = sheet.createRow(0);
        IntStream.range(0, columns.size()).forEach(c -> header.createCell(c).setCellValue(columns.get(c).name()));
        IntStream.range(0, rows.size()).forEach(r -> {
            Row row = sheet.createRow(r + 1);
            List<String> values = rows.get(r);
            IntStream.range(0, values.size()).forEach(c -> row.createCell(c).setCellValue(values.get(c)));
        });
        IntStream.range(0, columns.size()).forEach(sheet::autoSizeColumn);
    }
}
