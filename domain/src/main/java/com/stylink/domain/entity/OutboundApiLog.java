package com.stylink.domain.entity;

import com.stylink.domain.entity.base.BaseLogEntity;
import com.stylink.domain.enums.ExternalApiType;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * 외부 API 호출 로그 (아웃바운드, append-only)
 * PG / 배송 / 알림 / 인증 Mock 호출 기록
 *
 * 기록 주체: external-mock 구현체 (OutboundApiLogWriter, 별도 트랜잭션)
 * 민감정보: 전화번호는 마스킹, 인증번호·카드번호 등은 남기지 않음
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "outbound_api_log")
public class OutboundApiLog extends BaseLogEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 연관 주문 ID (인증·알림처럼 주문과 무관한 호출은 null)
    @Column(name = "order_id")
    private Long orderId;

    // 호출 대상 시스템
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "api_type", nullable = false, length = 30)
    private ExternalApiType apiType;

    @Column(name = "request_body", columnDefinition = "TEXT")
    private String requestBody;

    @Column(name = "response_body", columnDefinition = "TEXT")
    private String responseBody;

    @Column(name = "status_code")
    private Integer statusCode;

    private OutboundApiLog(ExternalApiType apiType, Long orderId,
                           String requestBody, String responseBody, Integer statusCode) {
        if (apiType == null) {
            throw new IllegalArgumentException("apiType은 필수입니다.");
        }
        this.apiType = apiType;
        this.orderId = orderId;
        this.requestBody = requestBody;
        this.responseBody = responseBody;
        this.statusCode = statusCode;
    }

    /** 주문과 무관한 호출 (인증, 알림 등) */
    public static OutboundApiLog of(ExternalApiType apiType, String requestBody,
                                    String responseBody, Integer statusCode) {
        return new OutboundApiLog(apiType, null, requestBody, responseBody, statusCode);
    }

    /** 주문 연관 호출 (PG, 배송) */
    public static OutboundApiLog ofOrder(ExternalApiType apiType, Long orderId, String requestBody,
                                         String responseBody, Integer statusCode) {
        if (orderId == null) {
            throw new IllegalArgumentException("orderId는 필수입니다.");
        }
        return new OutboundApiLog(apiType, orderId, requestBody, responseBody, statusCode);
    }
}
