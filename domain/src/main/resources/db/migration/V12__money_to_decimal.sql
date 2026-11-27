-- 금액 칸 통일: BIGINT → DECIMAL(15,2) (Java는 BigDecimal)
-- 수수료/부분취소 안분 등에서 원 미만 금액이 생길 때 잘림 없이 계산하기 위함
-- 최종 금액은 BusinessPolicy의 반올림 규칙(MONEY_SCALE / MONEY_ROUNDING)으로 원 단위 확정 후 저장 (예: 10000.00)
-- MODIFY는 칸을 통째로 다시 정의하므로 DEFAULT / COMMENT도 다시 적음
ALTER TABLE member          MODIFY COLUMN total_purchase_amount DECIMAL(15,2) NOT NULL DEFAULT 0 COMMENT '누적 구매금액 (VIP 기준, 출장비 제외)';
ALTER TABLE product         MODIFY COLUMN price        DECIMAL(15,2) NOT NULL COMMENT '현재 가격';
ALTER TABLE product_history MODIFY COLUMN price        DECIMAL(15,2) NOT NULL COMMENT '변경 전 가격';
ALTER TABLE orders          MODIFY COLUMN total_amount DECIMAL(15,2) NOT NULL COMMENT '총 주문금액';
ALTER TABLE order_item      MODIFY COLUMN price        DECIMAL(15,2) NOT NULL COMMENT '주문 시점 단가 스냅샷';
ALTER TABLE payment         MODIFY COLUMN amount       DECIMAL(15,2) NOT NULL COMMENT '결제금액';
ALTER TABLE reservation     MODIFY COLUMN travel_fee   DECIMAL(15,2) NOT NULL DEFAULT 0 COMMENT '출장비 (예약 시점 금액, VIP 무료면 0) — 현장 결제 때 옷값과 합산';
