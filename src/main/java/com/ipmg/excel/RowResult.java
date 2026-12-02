package com.ipmg.excel;

import java.io.Serializable;

/** 엑셀 한 행의 해석 결과. rowNumber는 엑셀 행 번호(1부터). error가 null이면 정상. */
public record RowResult<T extends Serializable>(String sheet, int rowNumber, T form, String error) implements Serializable {

    public static <T extends Serializable> RowResult<T> ok(String sheet, int rowNumber, T form) {
        return new RowResult<>(sheet, rowNumber, form, null);
    }

    public static <T extends Serializable> RowResult<T> failed(String sheet, int rowNumber, String error) {
        return new RowResult<>(sheet, rowNumber, null, error == null ? "행을 해석할 수 없습니다" : error);
    }

    public boolean ok() { return error == null; }

    /** 폼은 유지한 채 오류만 표시한 사본. */
    public RowResult<T> withError(String message) { return new RowResult<>(sheet, rowNumber, form, message); }
}
