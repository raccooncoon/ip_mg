package com.ipmg.excel;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

/** 테스트용 인메모리 워크북 빌더. Number 값은 숫자 셀, 그 외는 문자열 셀, null은 빈 셀. */
final class Wb {
    private final XSSFWorkbook wb = new XSSFWorkbook();

    Wb sheet(String name, Object[]... rows) {
        Sheet s = wb.createSheet(name);
        for (int r = 0; r < rows.length; r++) {
            Row row = s.createRow(r);
            for (int c = 0; c < rows[r].length; c++) {
                Object v = rows[r][c];
                if (v == null) continue;
                if (v instanceof Number n) row.createCell(c).setCellValue(n.doubleValue());
                else row.createCell(c).setCellValue(v.toString());
            }
        }
        return this;
    }

    static Object[] row(Object... cells) { return cells; }

    InputStream stream() {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            wb.write(out);
            wb.close();
            return new ByteArrayInputStream(out.toByteArray());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
