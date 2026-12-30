# ERD 다이어그램 — 1차 (온라인)

> 실제 DB 스키마(Flyway V12) 기준, 테이블별 칸 전부 표시
> **공통 Audit 칸은 생략**: 일반 테이블은 작성자/작성일자/수정자/수정일자, 이력 테이블은 작성자/작성일자 ([erd.md](erd.md) "공통 Audit 필드" 참고)
> 칸 상세(제약조건, 설명)는 [erd.md](erd.md) 테이블 표 참고
> 테이블이 바뀌면 **이 그림과 erd.md 표를 같이 수정** (V 파일 추가할 때 함께)
> IntelliJ에서 그림이 안 보이면: Settings → Languages & Frameworks → Markdown → Mermaid 켜기
> 2차(출장) 그림: [erd-diagram-2nd.md](erd-diagram-2nd.md)

```mermaid
erDiagram
    member ||--o| member_profile : "프로필"
    member ||--o{ wishlist : "찜"
    member ||--o| cart : "장바구니"
    member ||--o{ orders : "주문"

    category ||--o{ category : "상위-하위"
    category ||--o{ product : "분류"
    product ||--o{ product_history : "변경 이력"
    product ||--o{ wishlist : "찜 대상"
    product ||--o{ product_option : "SKU"

    product_option ||--|| inventory : "재고 1행"
    inventory ||--o{ inventory_log : "수량 이동 이력"

    cart ||--o{ cart_item : "담은 상품"
    product_option ||--o{ cart_item : "SKU"

    orders ||--o{ order_item : "주문 상품"
    product_option ||--o{ order_item : "SKU"
    orders ||--o{ order_history : "상태 이력"
    orders ||--o| payment : "결제"
    orders ||--o| delivery : "배송"

    member {
        bigint id PK
        varchar email UK "로그인 ID"
        varchar password "BCrypt"
        varchar phone "AES256 암호화"
        varchar phone_hash UK "HMAC-SHA256, 중복체크"
        varchar name
        varchar status "ACTIVE / WITHDRAWN"
        varchar auth_status "UNVERIFIED / VERIFIED"
        varchar grade "NORMAL / VIP"
        decimal total_purchase_amount "누적 구매금액"
        tinyint free_travel_used "VIP 무료 출장 사용 (2차)"
    }
    member_profile {
        bigint id PK
        bigint member_id FK,UK
        int height "cm"
        int weight "kg"
        varchar top_size
        varchar bottom_size
    }
    category {
        bigint id PK
        varchar name
        bigint parent_id FK "null = 대분류"
    }
    product {
        bigint id PK
        bigint category_id FK
        varchar name
        decimal price
        text description
        varchar image_url "URL (S3는 추후)"
        varchar status "ON_SALE / STOPPED"
    }
    product_history {
        bigint id PK
        bigint product_id FK
        varchar name "변경 전 값"
        decimal price "변경 전 값"
        text description "변경 전 값"
        varchar image_url "변경 전 값"
    }
    product_option {
        bigint id PK
        bigint product_id FK
        varchar color
        varchar size
    }
    inventory {
        bigint id PK
        bigint option_id FK,UK
        int available_qty "판매가능"
        int reserved_qty "예약됨"
        int in_transit_qty "이동중 (2차)"
        int unsellable_qty "판매불가"
        bigint version "낙관적 락"
    }
    inventory_log {
        bigint id PK
        bigint inventory_id FK
        varchar previous_status "어느 칸에서 (입고만 null)"
        varchar new_status "어느 칸으로"
        int quantity "옮겨진 수량"
        varchar reason "InventoryChangeReason"
        bigint order_id "원인 주문 (FK 없음)"
        bigint reservation_id "원인 예약 (FK 없음, 2차)"
        varchar description "불량 사유 등"
    }
    wishlist {
        bigint id PK
        bigint member_id FK "UK(member_id, product_id)"
        bigint product_id FK
    }
    cart {
        bigint id PK
        bigint member_id FK,UK
    }
    cart_item {
        bigint id PK
        bigint cart_id FK "UK(cart_id, option_id)"
        bigint option_id FK
        int quantity
    }
    orders {
        bigint id PK
        varchar order_number UK "ORD+날짜8+시퀀스5"
        bigint member_id FK
        varchar order_type "ONLINE / FIELD"
        bigint reservation_id FK "FIELD만 (2차)"
        varchar status
        decimal total_amount
        bigint version "낙관적 락"
    }
    order_item {
        bigint id PK
        bigint order_id FK
        bigint option_id FK
        varchar name "상품명 스냅샷"
        varchar option_name "옵션 스냅샷"
        decimal price "단가 스냅샷"
        int quantity
    }
    order_history {
        bigint id PK
        bigint order_id FK
        varchar status
    }
    payment {
        bigint id PK
        bigint order_id FK,UK
        varchar status
        decimal amount
        varchar pg_transaction_id
        varchar fail_code
        varchar fail_message
    }
    delivery {
        bigint id PK
        bigint order_id FK,UK
        varchar status
        varchar zip_code
        varchar address
        varchar address_detail
        varchar tracking_number
        datetime delivered_at "반품 7일, 구매확정 기준"
    }
    outbound_api_log {
        bigint id PK
        bigint order_id "FK 없음"
        varchar api_type "PG / DELIVERY / NOTIFICATION / AUTH"
        text request_body
        text response_body
        int status_code
    }
    inbound_api_log {
        bigint id PK
        bigint order_id "FK 없음"
        varchar api_source "DELIVERY / PG 등"
        text request_body
        text response_body
        int status_code
    }
```

> `outbound_api_log` / `inbound_api_log`는 FK 없이 order_id 값만 저장 → 선 없음
> `admin`은 2차 그림 참고 (1차에서는 BO 로그인 계정으로만 사용, FK 관계 없음)
