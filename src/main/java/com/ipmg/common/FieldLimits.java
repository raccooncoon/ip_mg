package com.ipmg.common;

/** 문자열 입력 길이 한도. 엔티티 열 길이, 폼 검증, 엑셀 가져오기가 모두 여기를 참조한다. */
public final class FieldLimits {
    private FieldLimits() {}

    /** 사용자, 용도, 정책 이름. */
    public static final int SHORT = 200;
    /** 비고, 설명. */
    public static final int LONG = 2000;
}
