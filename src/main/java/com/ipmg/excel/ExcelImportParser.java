package com.ipmg.excel;

import static com.ipmg.excel.ExcelColumns.*;
import com.ipmg.excel.ExcelColumns.Column;

import com.ipmg.common.FieldLimits;
import com.ipmg.common.IpRange;
import com.ipmg.ip.IpRecordForm;
import com.ipmg.policy.FirewallPolicyForm;
import com.ipmg.policy.FirewallPolicyService;
import com.ipmg.policy.Protocol;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Component;

/** 엑셀 파일을 읽어 행 단위 검증 결과(ImportPreview)로 바꾼다. DB는 보지 않는다. */
@Component
public class ExcelImportParser {

    /** 한 행: 정식 열 이름 → trim된 셀 문자열(없으면 빈 문자열). */
    private record RawRow(int rowNumber, Map<String, String> cells) {
        String get(Column c) { return cells.getOrDefault(c.name(), ""); }
    }

    public ImportPreview parse(InputStream in) {
        try (Workbook wb = WorkbookFactory.create(in)) {
            DataFormatter fmt = new DataFormatter();
            FormulaEvaluator eval = wb.getCreationHelper().createFormulaEvaluator();
            List<String> errors = new ArrayList<>();
            List<RowResult<IpRecordForm>> ipRows =
                    readSheet(wb, IP_SHEET, IP_COLUMNS, fmt, eval, errors, ExcelImportParser::toIpForm);
            List<RowResult<FirewallPolicyForm>> policyRows =
                    readSheet(wb, POLICY_SHEET, POLICY_COLUMNS, fmt, eval, errors, ExcelImportParser::toPolicyForm);
            return new ImportPreview(null, ipRows, policyRows, List.copyOf(errors));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static <T extends Serializable> List<RowResult<T>> readSheet(
            Workbook wb, String sheetName, List<Column> columns, DataFormatter fmt, FormulaEvaluator eval,
            List<String> sheetErrors, BiFunction<RawRow, String, RowResult<T>> mapper) {
        Sheet sheet = wb.getSheet(sheetName);
        if (sheet == null) {
            sheetErrors.add("'" + sheetName + "' 시트가 없습니다");
            return List.of();
        }
        Map<Column, Integer> index = headerIndex(sheet.getRow(sheet.getFirstRowNum()), columns, fmt, eval);
        String missing = columns.stream()
                .filter(c -> c.required() && !index.containsKey(c))
                .map(Column::name).collect(Collectors.joining(", "));
        if (!missing.isEmpty()) {
            sheetErrors.add("'" + sheetName + "' 시트에 필수 열이 없습니다: " + missing);
            return List.of();
        }
        return IntStream.rangeClosed(sheet.getFirstRowNum() + 1, sheet.getLastRowNum())
                .mapToObj(r -> toRawRow(sheet.getRow(r), r + 1, index, fmt, eval))
                .flatMap(Optional::stream)
                .map(raw -> mapper.apply(raw, sheetName))
                .toList();
    }

    /** 헤더 행에서 열 → 셀 인덱스. 같은 열이 여러 번 나오면 앞의 것을 쓴다. */
    private static Map<Column, Integer> headerIndex(Row header, List<Column> columns, DataFormatter fmt, FormulaEvaluator eval) {
        Map<Column, Integer> index = new HashMap<>();
        if (header == null) return index;
        for (Cell cell : header) {
            String text = text(cell, fmt, eval);
            columns.stream().filter(c -> c.matches(text)).findFirst()
                    .ifPresent(c -> index.putIfAbsent(c, cell.getColumnIndex()));
        }
        return index;
    }

    /** 모든 칸이 빈 행은 Optional.empty(). */
    private static Optional<RawRow> toRawRow(Row row, int rowNumber, Map<Column, Integer> index,
                                             DataFormatter fmt, FormulaEvaluator eval) {
        if (row == null) return Optional.empty();
        Map<String, String> cells = index.entrySet().stream().collect(Collectors.toMap(
                e -> e.getKey().name(), e -> text(row.getCell(e.getValue()), fmt, eval)));
        // 인식하지 못하는 열에만 값이 있어도 데이터 행으로 보지 않는다.
        boolean blank = cells.values().stream().allMatch(String::isEmpty);
        return blank ? Optional.empty() : Optional.of(new RawRow(rowNumber, cells));
    }

    private static String text(Cell cell, DataFormatter fmt, FormulaEvaluator eval) {
        return cell == null ? "" : fmt.formatCellValue(cell, eval).strip();
    }

    // ---- 행 → 폼 ----

    private static RowResult<IpRecordForm> toIpForm(RawRow raw, String sheet) {
        try {
            String address = IpRange.parse(required(raw, ADDRESS)).text();
            var status = lookup(STATUS_VALUES, required(raw, STATUS), "상태");
            limit(raw, OWNER, FieldLimits.SHORT);
            limit(raw, PURPOSE, FieldLimits.SHORT);
            limit(raw, MEMO, FieldLimits.LONG);
            return RowResult.ok(sheet, raw.rowNumber(), new IpRecordForm(
                    address, raw.get(OWNER), raw.get(PURPOSE), status, raw.get(MEMO)));
        } catch (RuntimeException e) {
            return RowResult.failed(sheet, raw.rowNumber(), e.getMessage());
        }
    }

    private static RowResult<FirewallPolicyForm> toPolicyForm(RawRow raw, String sheet) {
        try {
            String source = IpRange.parse(required(raw, SOURCE)).text();
            String destination = IpRange.parse(required(raw, DESTINATION)).text();
            Protocol protocol = protocol(required(raw, PROTOCOL));
            var action = lookup(ACTION_VALUES, required(raw, ACTION), "동작");
            String ports = FirewallPolicyService.normalizePorts(raw.get(PORTS));
            limit(raw, POLICY_NAME, FieldLimits.SHORT);
            limit(raw, DESCRIPTION, FieldLimits.LONG);
            return RowResult.ok(sheet, raw.rowNumber(), new FirewallPolicyForm(
                    raw.get(POLICY_NAME), source, destination, protocol, ports, action, raw.get(DESCRIPTION)));
        } catch (RuntimeException e) {
            return RowResult.failed(sheet, raw.rowNumber(), e.getMessage());
        }
    }

    private static String required(RawRow raw, Column column) {
        String v = raw.get(column);
        if (v.isEmpty()) throw new IllegalArgumentException(column.name() + " 값이 비어 있습니다");
        return v;
    }

    private static void limit(RawRow raw, Column column, int max) {
        if (raw.get(column).length() > max) {
            throw new IllegalArgumentException(column.name() + josa(column.name()) + " " + max + "자를 넘을 수 없습니다");
        }
    }

    /** 받침이 있으면 "은", 없으면 "는". */
    private static String josa(String word) {
        char c = word.charAt(word.length() - 1);
        boolean batchim = c >= 0xAC00 && c <= 0xD7A3 && (c - 0xAC00) % 28 != 0;
        return batchim ? "은" : "는";
    }

    private static <E> E lookup(Map<String, E> values, String text, String label) {
        E found = values.get(normalize(text));
        if (found == null) throw new IllegalArgumentException("알 수 없는 " + label + ": " + text);
        return found;
    }

    private static Protocol protocol(String text) {
        Function<String, Protocol> byName = t -> Arrays.stream(Protocol.values())
                .filter(p -> p.name().equalsIgnoreCase(t)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("알 수 없는 프로토콜: " + t));
        return byName.apply(text);
    }
}
