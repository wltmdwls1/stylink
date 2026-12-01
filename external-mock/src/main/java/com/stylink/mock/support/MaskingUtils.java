package com.stylink.mock.support;

/**
 * Mock 공통 — 로그용 민감정보 마스킹
 */
public final class MaskingUtils {

    private MaskingUtils() {
    }

    /** 전화번호 가운데 마스킹 — 01012345678 → 010****5678 (숫자 7자리 미만이면 전부 마스킹) */
    public static String maskPhone(String phone) {
        if (phone == null) {
            return null;
        }
        String digits = phone.replaceAll("[^0-9]", "");
        if (digits.length() < 7) {
            return "*".repeat(digits.length());
        }
        int tail = 4;
        int head = 3;
        return digits.substring(0, head)
                + "*".repeat(digits.length() - head - tail)
                + digits.substring(digits.length() - tail);
    }
}
