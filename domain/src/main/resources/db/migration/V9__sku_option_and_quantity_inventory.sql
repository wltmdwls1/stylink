-- 재고 구조 변경 (A-9): 옷 한 벌 = 1행  →  SKU(상품 옵션) 1행 + 상태별 수량 칸

-- 왜 바꾸나
--   - 인기 상품은 SKU당 수천~수만 장 → 한 벌씩 행을 두면 행 수/입고 INSERT/COUNT 부담
--   - 실제로 필요한 건 "어느 한 벌"이 아니라 "몇 장이 어느 상태인가" + "어느 주문/예약 때문인가"
--     → 수량 칸 + inventory_log(order_id / reservation_id) + reservation_item 수량으로 해결
--   - 상태 이동이 한 행 UPDATE로 끝남 (예: available_qty -1, reserved_qty +1) → 초과 판매 방지가 단순
--   - 개별 추적(바코드/RFID)이 필요해지면 WMS(창고관리시스템)로 분리 — 확장 포인트

-- 영향 테이블은 모두 데이터 0건에서 적용 (2026-11-27 확인) → 컬럼 하나씩 바꾸지 않고 다시 생성
-- (FK에 묶인 유니크 키를 바꾸는 순서 문제를 피하기 위함)

DROP TABLE inventory_log;
DROP TABLE cart_item;
DROP TABLE order_item;
DROP TABLE reservation_item;
DROP TABLE inventory;

-- 1) 상품 옵션 (SKU) — 손님이 실제로 고르는 단위 (상품 + 컬러 + 사이즈)
--    가격은 product에 둠 (옵션별 가격 차이는 확장 포인트)
CREATE TABLE product_option
(
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    product_id BIGINT      NOT NULL,
    color      VARCHAR(30) NOT NULL COMMENT '컬러 (예: 블랙)',
    size       VARCHAR(10) NOT NULL COMMENT '사이즈 (예: M)',
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_product_option_product_color_size (product_id, color, size),
    CONSTRAINT fk_product_option_product FOREIGN KEY (product_id) REFERENCES product (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 2) 재고 — SKU당 1행, 상태별 수량 칸
--    SOLD(판매완료)는 칸 없음: 창고에서 나간 수량이라 판매 수량은 주문(order_item)에서 계산
--    CHECK: 어떤 칸도 음수가 될 수 없음 (초과 판매 최종 방어선)
CREATE TABLE inventory
(
    id             BIGINT      NOT NULL AUTO_INCREMENT,
    option_id      BIGINT      NOT NULL,
    available_qty  INT         NOT NULL DEFAULT 0 COMMENT 'AVAILABLE(판매가능) 수량',
    reserved_qty   INT         NOT NULL DEFAULT 0 COMMENT 'RESERVED(예약됨) 수량 — 1차 주문 / 2차 예약 공통',
    in_transit_qty INT         NOT NULL DEFAULT 0 COMMENT 'IN_TRANSIT(이동중) 수량 — 2차 전용',
    unsellable_qty INT         NOT NULL DEFAULT 0 COMMENT 'UNSELLABLE(판매불가) 수량 — 1차 반품 불량 / 2차 반납 불량',
    version        BIGINT      NOT NULL DEFAULT 0 COMMENT '낙관적 락 (조건부 UPDATE 방식이면 미사용 가능 — 구현 시 결정)',
    created_at     DATETIME(6) NOT NULL,
    updated_at     DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_inventory_option_id (option_id),
    CONSTRAINT fk_inventory_option FOREIGN KEY (option_id) REFERENCES product_option (id),
    CONSTRAINT chk_inventory_qty_non_negative CHECK (
        available_qty >= 0 AND reserved_qty >= 0 AND in_transit_qty >= 0 AND unsellable_qty >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 3) 재고 이력 (append-only) — "몇 개가 어디서 어디로, 무엇 때문에"
--    한 벌씩 추적하지 않으므로 원인(order_id / reservation_id)을 여기 남김
--    입고처럼 원인 주문/예약이 없으면 둘 다 NULL
--    order_id / reservation_id는 FK 없음 (로그 테이블 — outbound/inbound_api_log와 같은 방식)
CREATE TABLE inventory_log
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    inventory_id    BIGINT       NOT NULL,
    previous_status VARCHAR(20)  NOT NULL,
    new_status      VARCHAR(20)  NOT NULL,
    quantity        INT          NOT NULL COMMENT '옮겨진 수량 (항상 양수)',
    reason          VARCHAR(30)  NOT NULL COMMENT '이벤트 타입 Enum (RESERVED_BY_ORDER 등)',
    order_id        BIGINT       NULL     COMMENT '원인 주문 (1차 주문 / 2차 현장 주문)',
    reservation_id  BIGINT       NULL     COMMENT '원인 예약 (2차)',
    description     VARCHAR(255) NULL     COMMENT '추가 맥락 (자유텍스트, 불량 사유 등)',
    created_at      DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    KEY idx_inventory_log_inventory_id (inventory_id),
    KEY idx_inventory_log_order_id (order_id),
    KEY idx_inventory_log_reservation_id (reservation_id),
    CONSTRAINT fk_inventory_log_inventory FOREIGN KEY (inventory_id) REFERENCES inventory (id),
    CONSTRAINT chk_inventory_log_quantity_positive CHECK (quantity > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 4) 장바구니 상품 (1차) — 같은 SKU를 또 담으면 행 추가 대신 quantity 증가
CREATE TABLE cart_item
(
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    cart_id    BIGINT      NOT NULL,
    option_id  BIGINT      NOT NULL,
    quantity   INT         NOT NULL DEFAULT 1,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_cart_item_cart_option (cart_id, option_id),
    CONSTRAINT fk_cart_item_cart   FOREIGN KEY (cart_id)   REFERENCES cart (id),
    CONSTRAINT fk_cart_item_option FOREIGN KEY (option_id) REFERENCES product_option (id),
    CONSTRAINT chk_cart_item_quantity_positive CHECK (quantity > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 5) 주문 상품 (append-only, 1차 ONLINE / 2차 FIELD 공통)
--    name / option_name / price는 주문 시점 스냅샷
CREATE TABLE order_item
(
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    order_id    BIGINT       NOT NULL,
    option_id   BIGINT       NOT NULL,
    name        VARCHAR(100) NOT NULL COMMENT '주문 시점 상품명 스냅샷',
    option_name VARCHAR(50)  NOT NULL COMMENT '주문 시점 옵션 스냅샷 (예: 블랙 / M)',
    price       BIGINT       NOT NULL COMMENT '주문 시점 단가 스냅샷',
    quantity    INT          NOT NULL,
    created_at  DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    KEY idx_order_item_order_id (order_id),
    CONSTRAINT fk_order_item_order  FOREIGN KEY (order_id)  REFERENCES orders (id),
    CONSTRAINT fk_order_item_option FOREIGN KEY (option_id) REFERENCES product_option (id),
    CONSTRAINT chk_order_item_quantity_positive CHECK (quantity > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- 6) 예약 상품 (2차) — 예약 1건에 SKU별로 몇 벌 가져가는지
--    미반납 수량 = quantity - sold_qty - returned_qty  → 반납 확인 / 반납 지연 알림 대상
--    옷 최대 개수(일반 5 / VIP 10)는 예약의 quantity 합계로 검사
--    (기존 returned_at 대체: 같은 SKU가 다른 예약으로 나가도 예약 행마다 수량으로 구분됨)
CREATE TABLE reservation_item
(
    id             BIGINT      NOT NULL AUTO_INCREMENT,
    reservation_id BIGINT      NOT NULL,
    option_id      BIGINT      NOT NULL,
    quantity       INT         NOT NULL COMMENT '가져간 수량',
    sold_qty       INT         NOT NULL DEFAULT 0 COMMENT '현장 구매 수량 (현장 결제 성공 시)',
    returned_qty   INT         NOT NULL DEFAULT 0 COMMENT '반납 확인 수량 (BO 반납 검수 시, 정상+불량)',
    created_at     DATETIME(6) NOT NULL,
    updated_at     DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_reservation_item_reservation_option (reservation_id, option_id),
    KEY idx_reservation_item_option_id (option_id),
    CONSTRAINT fk_reservation_item_reservation FOREIGN KEY (reservation_id) REFERENCES reservation (id),
    CONSTRAINT fk_reservation_item_option      FOREIGN KEY (option_id)      REFERENCES product_option (id),
    CONSTRAINT chk_reservation_item_qty CHECK (
        quantity > 0 AND sold_qty >= 0 AND returned_qty >= 0 AND sold_qty + returned_qty <= quantity)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
