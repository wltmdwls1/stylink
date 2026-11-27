package com.stylink.domain.policy;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 비즈니스 정책 값 모음 (fo-api / bo-api / batch 공통)
 *
 * - 환경(개발/운영)마다 다른 값이 아니므로 yml이 아닌 domain 모듈에 둠
 * - 등급마다 다른 값(출장 옷 개수)은 MemberGrade Enum에 둠
 * - 확장 포인트: 운영자가 바꾸는 금액(출장비, VIP 기준 등)은 DB 정책 테이블 + BO 화면 수정 + 변경 이력으로 이전
 *   (예약에는 예약 시점 출장비를 reservation.travel_fee로 저장하므로 이전해도 기존 예약 영향 없음)
 */
public final class BusinessPolicy {

    private BusinessPolicy() {
    }

    // ===== 금액 규칙 (1차/2차 공통) =====
    // 금액은 BigDecimal + DECIMAL(15,2) — 상수는 문자열로 생성 (new BigDecimal(0.1)은 double 오차가 그대로 들어감)
    // 비교는 compareTo (equals는 scale까지 비교 → 10000 ≠ 10000.00)

    /** 최종 금액 자릿수 — 원 단위 확정 (DB는 DECIMAL(15,2)로 계산 여유를 둠) */
    public static final int MONEY_SCALE = 0;

    /** 원 미만 처리 — 반올림. 나눗셈·비율 계산(수수료, 부분취소 안분) 후 반드시 setScale(MONEY_SCALE, MONEY_ROUNDING) */
    public static final RoundingMode MONEY_ROUNDING = RoundingMode.HALF_UP;

    // ===== 공통 (1차/2차) =====

    /** VIP 기준 누적 구매금액 (원) — 1차 구매확정 / 2차 현장 결제 시 반영, 출장비 제외 */
    public static final BigDecimal VIP_THRESHOLD_AMOUNT = new BigDecimal("1000000");

    // ===== 1차 (온라인) =====

    /** 결제대기 만료 (분) — 서버 판단 기준 (화면 타이머는 10분, 5분 여유) */
    public static final int PAYMENT_EXPIRE_MINUTES = 15;

    /** 반품 가능 기간 (일) — 배송완료(delivery.delivered_at) 기준, 지나면 batch 구매확정 */
    public static final int RETURN_PERIOD_DAYS = 7;

    // ===== 2차 (출장) =====

    /** 기본 출장비 (원) — 현장 후불, 예약 시점 금액을 reservation.travel_fee에 저장 */
    public static final BigDecimal TRAVEL_FEE = new BigDecimal("20000");

    /** VIP 무료 출장 취소 시 무료 기회 복구 기준 (시간) — 출장 이 시간 전까지 고객 취소면 복구, 이내면 소진 */
    public static final int FREE_TRAVEL_RESTORE_HOURS = 24;

    /**
     * 출장 시 같은 SKU(상품+컬러+사이즈) 최대 벌수 — 입어보고 고르는 서비스라 같은 옷은 1벌만
     * 같은 옷 추가 구매는 온라인 주문으로 안내 (온라인 주문 연결은 확장 포인트)
     * 총 벌수 상한(일반 5 / VIP 10)은 MemberGrade.maxStylingItems
     */
    public static final int FIELD_MAX_PER_SKU = 1;

    /** 반납 지연 알림 기준 (시간) — 예약 COMPLETED 후 이 시간이 지나도 반납 확인 안 된 재고 → 스타일리스트 + 담당 매니저 알림 */
    public static final int RETURN_DELAY_ALERT_HOURS = 24;
}
