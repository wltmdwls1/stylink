package com.stylink.domain.external.auth;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 인증번호 확인 결과 — 어떤 예외/메시지로 응답할지는 호출하는 Service가 결정
 */
@Getter
@RequiredArgsConstructor
public enum AuthVerifyResult {

    VERIFIED("인증 성공"),
    MISMATCH("인증번호 불일치"),
    EXPIRED("인증번호 만료"),
    NOT_REQUESTED("발송 요청 없음"),
    TOO_MANY_ATTEMPTS("시도 횟수 초과");

    private final String description;

    public boolean isSuccess() {
        return this == VERIFIED;
    }
}
