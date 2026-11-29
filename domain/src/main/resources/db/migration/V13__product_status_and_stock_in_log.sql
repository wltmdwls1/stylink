-- 1) 상품 판매 상태 (1차/2차 공통) — 상품을 내릴 방법이 없던 문제 보완
--    ON_SALE(판매중) / STOPPED(판매중지). 품절은 칸이 아니라 재고 수량(available_qty)으로 판단
--    fo-api 목록/상세/주문/찜/예약은 ON_SALE만 대상
ALTER TABLE product
    ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'ON_SALE' COMMENT '판매 상태 (ON_SALE 판매중 / STOPPED 판매중지)' AFTER image_url;

-- 2) 재고 입고 이력 (1차 BO) — 입고는 "이전 상태"가 없으므로 previous_status NULL 허용
--    NULL = 밖에서 새로 들어온 수량 (reason = STOCKED_BY_ADMIN). 그 외 reason은 항상 값 있음
--    MODIFY는 칸을 통째로 다시 정의하므로 COMMENT도 다시 적음
ALTER TABLE inventory_log
    MODIFY COLUMN previous_status VARCHAR(20) NULL COMMENT '이전 상태 (입고 STOCKED_BY_ADMIN일 때만 NULL)';
