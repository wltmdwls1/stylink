# ERD 다이어그램 — 2차 (O2O 출장)

> 실제 DB 스키마(Flyway V12) 기준, 테이블별 칸 전부 표시
> **공통 Audit 칸은 생략**: 일반 테이블은 작성자/작성일자/수정자/수정일자, 이력 테이블은 작성자/작성일자 ([erd.md](erd.md) "공통 Audit 필드" 참고)
> 칸 상세(제약조건, 설명)는 [erd.md](erd.md) 테이블 표 참고
> 테이블이 바뀌면 **이 그림과 erd.md 표를 같이 수정** (V 파일 추가할 때 함께)
> IntelliJ에서 그림이 안 보이면: Settings → Languages & Frameworks → Markdown → Mermaid 켜기
> 1차(온라인) 그림: [erd-diagram-1st.md](erd-diagram-1st.md)
> member / product_option / inventory / orders는 1차와 같은 테이블 (2차에서 쓰는 관계를 보이려고 다시 표시)

```mermaid
erDiagram
    admin ||--o{ stylist : "담당 매니저"
    stylist ||--o{ stylist_schedule : "가능 일정"
    stylist ||--o{ reservation : "담당"
    stylist_schedule ||--o| reservation : "예약된 일정"
    member ||--o{ reservation : "예약"

    reservation ||--o{ reservation_item : "가져갈 옷"
    product_option ||--o{ reservation_item : "SKU"
    product_option ||--|| inventory : "재고 1행"

    reservation ||--o| orders : "현장 주문 (FIELD)"

    admin {
        bigint id PK
        varchar email UK "로그인 ID"
        varchar password "BCrypt"
        varchar name
        varchar role "SUPER_ADMIN / MANAGER"
    }
    stylist {
        bigint id PK
        bigint manager_id FK "admin (MANAGER)"
        varchar name
        varchar email UK "bo-api 로그인 ID"
        varchar password "BCrypt"
        varchar phone "AES256 암호화"
        varchar phone_hash UK "HMAC-SHA256"
        varchar profile_image_url "S3"
    }
    stylist_schedule {
        bigint id PK
        bigint stylist_id FK
        datetime available_at
        tinyint is_booked
        bigint version "낙관적 락"
    }
    member {
        bigint id PK
        varchar email UK
        varchar password
        varchar phone
        varchar phone_hash UK
        varchar name
        varchar status
        varchar auth_status
        varchar grade "옷 일반 5 / VIP 10벌"
        decimal total_purchase_amount
        tinyint free_travel_used "VIP 무료 출장 사용"
    }
    reservation {
        bigint id PK
        bigint member_id FK
        bigint stylist_id FK
        bigint stylist_schedule_id FK
        varchar status "CONFIRMED / IN_PROGRESS / COMPLETED / CANCELLED"
        datetime scheduled_at
        varchar zip_code "서울 01~08"
        varchar address
        varchar request_memo "고객 요청"
        decimal travel_fee "예약 시점 출장비"
        datetime started_at "출장 시작"
        datetime completed_at "반납 지연 기준"
    }
    reservation_item {
        bigint id PK
        bigint reservation_id FK "UK(reservation_id, option_id)"
        bigint option_id FK
        int quantity "SKU당 1벌"
        int sold_qty "현장 구매"
        int returned_qty "반납 확인"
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
        int in_transit_qty "이동중"
        int unsellable_qty "판매불가"
        bigint version "낙관적 락"
    }
    orders {
        bigint id PK
        varchar order_number UK
        bigint member_id FK
        varchar order_type "FIELD"
        bigint reservation_id FK
        varchar status "PENDING / PAID / FAILED"
        decimal total_amount "옷값 + 출장비"
        bigint version "낙관적 락"
    }
```
