-- 작성자 / 수정자 추가 (B-1)
-- 작성일자(created_at) / 수정일자(updated_at)는 V1부터 있음 → 작성자/수정자 2칸을 더해 4칸 세트 완성

-- 값 형식: "누가"를 문자열 하나로 저장
--   MEMBER:5   고객 5번 (fo-api)
--   ADMIN:3    관리자 3번 (bo-api)
--   STYLIST:7  스타일리스트 7번 (bo-api)
--   SYSTEM     배치, 회원가입처럼 로그인 전 동작
-- 숫자 ID만 두면 member/admin/stylist ID가 겹쳐 어느 테이블인지 모름 → 유형을 문자열에 포함
-- 값은 JPA Auditing(@CreatedBy/@LastModifiedBy + AuditorAware)이 자동으로 채움 — Service에서 직접 세팅하지 않음

-- 일반 테이블 (BaseEntity): 작성자 + 수정자
-- 이력 테이블 (BaseLogEntity, INSERT 전용): 작성자만
-- 모든 테이블 데이터 0건에서 적용 (2026-11-27 확인)

ALTER TABLE admin
    ADD COLUMN created_by VARCHAR(50) NOT NULL COMMENT '작성자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER created_at,
    ADD COLUMN updated_by VARCHAR(50) NOT NULL COMMENT '수정자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER updated_at;
ALTER TABLE cart
    ADD COLUMN created_by VARCHAR(50) NOT NULL COMMENT '작성자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER created_at,
    ADD COLUMN updated_by VARCHAR(50) NOT NULL COMMENT '수정자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER updated_at;
ALTER TABLE cart_item
    ADD COLUMN created_by VARCHAR(50) NOT NULL COMMENT '작성자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER created_at,
    ADD COLUMN updated_by VARCHAR(50) NOT NULL COMMENT '수정자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER updated_at;
ALTER TABLE category
    ADD COLUMN created_by VARCHAR(50) NOT NULL COMMENT '작성자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER created_at,
    ADD COLUMN updated_by VARCHAR(50) NOT NULL COMMENT '수정자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER updated_at;
ALTER TABLE delivery
    ADD COLUMN created_by VARCHAR(50) NOT NULL COMMENT '작성자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER created_at,
    ADD COLUMN updated_by VARCHAR(50) NOT NULL COMMENT '수정자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER updated_at;
ALTER TABLE inventory
    ADD COLUMN created_by VARCHAR(50) NOT NULL COMMENT '작성자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER created_at,
    ADD COLUMN updated_by VARCHAR(50) NOT NULL COMMENT '수정자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER updated_at;
ALTER TABLE member
    ADD COLUMN created_by VARCHAR(50) NOT NULL COMMENT '작성자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER created_at,
    ADD COLUMN updated_by VARCHAR(50) NOT NULL COMMENT '수정자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER updated_at;
ALTER TABLE member_profile
    ADD COLUMN created_by VARCHAR(50) NOT NULL COMMENT '작성자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER created_at,
    ADD COLUMN updated_by VARCHAR(50) NOT NULL COMMENT '수정자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER updated_at;
ALTER TABLE orders
    ADD COLUMN created_by VARCHAR(50) NOT NULL COMMENT '작성자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER created_at,
    ADD COLUMN updated_by VARCHAR(50) NOT NULL COMMENT '수정자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER updated_at;
ALTER TABLE payment
    ADD COLUMN created_by VARCHAR(50) NOT NULL COMMENT '작성자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER created_at,
    ADD COLUMN updated_by VARCHAR(50) NOT NULL COMMENT '수정자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER updated_at;
ALTER TABLE product
    ADD COLUMN created_by VARCHAR(50) NOT NULL COMMENT '작성자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER created_at,
    ADD COLUMN updated_by VARCHAR(50) NOT NULL COMMENT '수정자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER updated_at;
ALTER TABLE product_option
    ADD COLUMN created_by VARCHAR(50) NOT NULL COMMENT '작성자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER created_at,
    ADD COLUMN updated_by VARCHAR(50) NOT NULL COMMENT '수정자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER updated_at;
ALTER TABLE reservation
    ADD COLUMN created_by VARCHAR(50) NOT NULL COMMENT '작성자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER created_at,
    ADD COLUMN updated_by VARCHAR(50) NOT NULL COMMENT '수정자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER updated_at;
ALTER TABLE reservation_item
    ADD COLUMN created_by VARCHAR(50) NOT NULL COMMENT '작성자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER created_at,
    ADD COLUMN updated_by VARCHAR(50) NOT NULL COMMENT '수정자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER updated_at;
ALTER TABLE stylist
    ADD COLUMN created_by VARCHAR(50) NOT NULL COMMENT '작성자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER created_at,
    ADD COLUMN updated_by VARCHAR(50) NOT NULL COMMENT '수정자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER updated_at;
ALTER TABLE stylist_schedule
    ADD COLUMN created_by VARCHAR(50) NOT NULL COMMENT '작성자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER created_at,
    ADD COLUMN updated_by VARCHAR(50) NOT NULL COMMENT '수정자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER updated_at;

-- 이력 테이블 (INSERT 전용 — 수정자/수정일자 없음)
ALTER TABLE product_history
    ADD COLUMN created_by VARCHAR(50) NOT NULL COMMENT '작성자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER created_at;
ALTER TABLE order_item
    ADD COLUMN created_by VARCHAR(50) NOT NULL COMMENT '작성자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER created_at;
ALTER TABLE order_history
    ADD COLUMN created_by VARCHAR(50) NOT NULL COMMENT '작성자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER created_at;
ALTER TABLE inventory_log
    ADD COLUMN created_by VARCHAR(50) NOT NULL COMMENT '작성자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER created_at;
ALTER TABLE outbound_api_log
    ADD COLUMN created_by VARCHAR(50) NOT NULL COMMENT '작성자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER created_at;
ALTER TABLE inbound_api_log
    ADD COLUMN created_by VARCHAR(50) NOT NULL COMMENT '작성자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER created_at;
ALTER TABLE wishlist
    ADD COLUMN created_by VARCHAR(50) NOT NULL COMMENT '작성자 (MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM)' AFTER created_at;
