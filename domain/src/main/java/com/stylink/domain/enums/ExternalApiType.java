package com.stylink.domain.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 외부 연동 대상 시스템 — outbound_api_log.api_type / inbound_api_log 구분용 (1차/2차 공통)
 */
@Getter
@RequiredArgsConstructor
public enum ExternalApiType {

    PG("결제(PG)"),
    DELIVERY("배송"),
    NOTIFICATION("알림"),
    AUTH("휴대폰 인증");

    private final String description;
}
