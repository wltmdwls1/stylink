-- 2차 고객 요청 메모 (B-1-2)
-- 고객이 예약할 때 스타일리스트에게 남기는 요청 사항 (예: "출근룩 위주로요, 주차는 B2")
--   - 찜(wishlist)이 아니라 예약 1건에 1개 — 요청은 대부분 예약 전체에 대한 것
--   - 찜은 "고객 + 상품" 목록만 유지 (INSERT 전용, 수량/메모 없음)
ALTER TABLE reservation
    ADD COLUMN request_memo VARCHAR(500) NULL COMMENT '고객 요청 메모 (스타일리스트에게 전달)' AFTER address;
