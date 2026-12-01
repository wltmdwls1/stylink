package com.stylink.domain.external.auth;

/**
 * 휴대폰 인증 외부 연동 (1차/2차 공통 — 회원가입 시 전화번호 인증)
 *
 * [DIP] 인터페이스는 domain, 구현체는 external-mock(MockAuthGateway)
 * → 실제 인증 업체로 바꿀 때 구현체만 교체, 호출하는 Service는 그대로
 *
 * [역할 경계] 인증번호 생성·발송·보관·만료·시도 횟수 제한은 "인증 업체" 쪽 일로 봄
 * 우리 Service는 결과(AuthVerifyResult)를 보고 회원 상태(UNVERIFIED → VERIFIED) 변경 / 예외 결정만 함
 *
 * 전화번호 형식 정리(하이픈 제거 등)는 호출하는 쪽 책임 — 같은 번호는 같은 문자열로 넘길 것
 */
public interface AuthGateway {

    /** 인증번호 발송 — 같은 번호로 다시 요청하면 이전 번호는 무효 (재발송) */
    void sendCode(String phone);

    /** 인증번호 확인 — 성공(VERIFIED) 시 그 번호는 소진되어 다시 쓸 수 없음 */
    AuthVerifyResult verify(String phone, String code);
}
