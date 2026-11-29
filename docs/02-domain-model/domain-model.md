# 도메인 모델 정의서 (Domain Model)

> 각 도메인의 책임 범위와 경계를 정의합니다.
> 상세 필드는 ERD 문서에서 다룹니다.

---

## 도메인 목록

| 도메인 | 한글명 | 오픈 단계 |
|--------|--------|----------|
| Member | 고객 | 1차/2차 공통 |
| MemberProfile | 고객 스타일링 프로필 (키/몸무게/사이즈) | 1차/2차 공통 (2차 필수) |
| Admin | 관리자 | 1차/2차 공통 |
| Category | 카테고리 | 1차/2차 공통 |
| Product | 상품 | 1차/2차 공통 |
| ProductHistory | 상품 이력 | 1차/2차 공통 |
| ProductOption | 상품 옵션 = SKU (상품+컬러+사이즈) | 1차/2차 공통 |
| Wishlist | 찜 | 1차/2차 공통 |
| Cart | 장바구니 | 1차 |
| CartItem | 장바구니 상품 | 1차 |
| Order | 주문 | 1차 |
| OrderItem | 주문 상품 | 1차 |
| OrderHistory | 주문 이력 | 1차 |
| Inventory | 재고 | 1차/2차 공통 |
| InventoryLog | 재고 변경 이력 | 1차/2차 공통 |
| Payment | 결제 | 1차/2차 공통 (Mock) |
| Delivery | 배송 | 1차 (Mock) |
| Stylist | 스타일리스트 | 2차 |
| StylistSchedule | 스타일리스트 가능 일정 | 2차 |
| Reservation | 예약 | 2차 |
| ReservationItem | 예약 상품 (예약 ↔ 재고 연결) | 2차 |
| OutboundApiLog | 외부 API 요청 로그 | 1차/2차 공통 |
| InboundApiLog | 외부 API 수신 로그 | 1차/2차 공통 |

---

## 1차 오픈 도메인

### Member (고객)
**책임:** 고객 계정 및 인증/등급 관리
- 회원가입, 로그인, 본인인증(Mock) 처리
- 회원 상태(status), 인증 상태(authStatus), 등급(grade) 독립 관리
- 누적 구매금액(`totalPurchaseAmount`) — 1차 구매확정 시 / 2차 현장 결제 PAID 시 반영 (출장비 제외), 바뀔 때마다 등급 재계산 (강등 없음)
- VIP 출장비 1회 무료 사용 여부(`freeTravelUsed`) — 2차
- fo-api를 통해 접근

**주요 관계:**
- `Wishlist` 소유
- `Cart` 소유
- `Order` 생성
- `Reservation` 신청 (2차)

---

### Admin (관리자)
**책임:** 관리자 계정 및 권한 관리
- bo-api를 통해 접근
- 권한에 따라 접근 가능한 기능 범위 제한

**권한 구분:**
| 권한 | 한글명 | 접근 범위 |
|------|--------|----------|
| `SUPER_ADMIN` | 최고관리자 | 전체 접근 |
| `MANAGER` | 매니저 | 주문/재고/예약/스타일리스트 배정 관리 |

> 스타일리스트는 Admin 권한이 아닌 **별도 계정(Stylist)** 으로 관리 → 아래 [Stylist](#stylist-스타일리스트) 섹션 참고

---

### Product (상품)
**책임:** 상품의 현재 정보 관리
- 상품명, 가격, 설명, 이미지, 카테고리 등 **현재 값**을 직접 보유
- 값이 바뀌면 변경 전 값을 `ProductHistory`에 남긴 뒤 수정
- 상품 등록/수정/판매중지는 bo-api(Admin)만 가능
- 판매 상태 `ProductStatus`: ON_SALE(판매중) / STOPPED(판매중지) — fo-api는 ON_SALE만 노출/주문, 품절은 재고 수량으로 판단
- 카테고리는 Flyway 기초 데이터(V14)로 관리 — 관리 API 없음
- 이미지는 URL 문자열만 저장 (S3 업로드는 추후)
- 상품 조회는 fo-api(Member) 가능

**주요 관계:**
- `Category` 에 속함 (N:1)
- `ProductOption`(SKU) 보유 (1:N) — 재고·장바구니·주문은 옵션 기준
- `ProductHistory` 로 변경 이력 관리 (1:N)
- `Wishlist` 에 담김 (찜은 상품 기준 — 옵션 선택 전 관심 단계)

---

### ProductHistory (상품 이력)
**책임:** 상품 정보 변경 이력 관리 (append-only)
- 상품명, 가격, 설명, 이미지가 바뀔 때 **변경 전 값**을 1행 INSERT (수정/삭제 없음)
- 현재 값은 `Product`에 있으므로 현재 여부/판매 종료일 칸 없음
- 용도: 가격 분쟁 시 "언제 가격이 바뀌었는지" 운영 기준 확인 (고객 기준은 OrderItem 스냅샷)

**이력 구조 예시:**
```
Product:        린넨셔츠 | 45,000   ← 현재 값

ProductHistory (변경 전 값만 쌓임)
ID | 상품명   | 가격   | 작성일자(=변경 시각)
1  | 린넨셔츠 | 39,000 | 2026-04-02
2  | 린넨셔츠 | 42,000 | 2026-05-10
```

**주요 관계:**
- `Product` 에 속함 (N:1)

---

### ProductOption (상품 옵션 = SKU) — V9
**책임:** 판매·재고 단위(SKU) 관리
- SKU = 상품 + 컬러 + 사이즈 (같은 조합은 UNIQUE)
- 재고, 장바구니, 주문 상품, 2차 예약 상품은 전부 이 옵션 기준

**주요 관계:**
- `Product` 에 속함 (N:1)
- `Inventory` 1:1 (SKU당 재고 1행)
- `CartItem` / `OrderItem` / `ReservationItem` 에서 참조

---

### Wishlist (찜)
**책임:** 고객의 관심 상품 관리
- 고객이 관심 있는 상품을 저장하는 기능 (1차/2차 공통)
- 1차: 온라인 쇼핑몰에서 관심 상품 저장 용도
- 2차: 스타일링 예약 시 찜 목록 기반으로 스타일리스트가 상품 준비 → 예약 트리거 역할

> 찜(Wishlist)과 장바구니(Cart)는 다른 개념
> - 찜: 관심 저장 (구매 의사 미확정)
> - 장바구니: 구매 직전 단계 (구매 의사 확정)

**주요 관계:**
- `Member` 소유
- `Product` 참조
- `Reservation` 에서 찜 목록 참조 (2차)

---

### Cart (장바구니)
**책임:** 고객의 구매 예정 상품 임시 저장
- 고객이 구매하려는 상품을 담아두는 공간
- 주문 생성 시 Cart → Order 전환
- 주문 완료 후 해당 CartItem 삭제

**주요 관계:**
- `Member` 소유 (1:1)
- `CartItem` 포함 (1:N)

---

### CartItem (장바구니 상품)
**책임:** 장바구니 내 개별 상품 관리
- 담은 옵션(SKU)과 수량 관리 (같은 장바구니에 같은 SKU는 1행 — 다시 담으면 수량 증가)

**주요 관계:**
- `Cart` 에 속함 (N:1)
- `ProductOption` 참조

---

### Order (주문)
**책임:** 주문 생성 및 상태 관리
- 주문 단위의 전체 흐름 관리
- 하나의 주문번호로 전체 진행 상황 추적
- **주문 유형** `orderType`: `ONLINE`(온라인, 1차) / `FIELD`(현장, 2차)
  - 1차 ONLINE: PENDING → PAID → IN_PREPARATION → IN_DELIVERY → DELIVERED → (7일 경과 batch) PURCHASE_CONFIRMED(구매확정), IN_DELIVERY 이후 취소 불가, 배송완료 7일 이내만 반품
  - 2차 FIELD: PENDING → PAID 에서 끝 (배송 없음, 반품 불가 — 확장 포인트), 실패 시 FAILED
    - 출장 끝날 때 현장 결제 1회 = 고른 옷 합계 + 출장비, 예약 1건당 PAID 최대 1건
  - 결제대기 15분 만료 배치는 ONLINE만 대상

**주요 관계:**
- `Member` 가 생성
- `Reservation` 에서 생성 (2차 FIELD만, N:1 — 결제 실패 후 재시도하면 한 예약에 현장 주문 여러 건 가능)
- `OrderItem` 포함 (1:N)
- `OrderHistory` 로 이력 관리
- `Payment` 와 1:1
- `Delivery` 와 1:1

---

### OrderItem (주문 상품)
**책임:** 주문 내 개별 상품 관리
- 주문한 옵션(SKU) + 수량, 주문 시점의 상품명·옵션명·단가 스냅샷 저장 (append-only)
- 스냅샷은 주문 시점의 `Product` / `ProductOption` 현재 값으로 생성
- 상품 정보가 나중에 변경되어도 주문 당시 정보 유지

**주요 관계:**
- `Order` 에 속함 (N:1)
- `ProductOption` 참조
- `Inventory` RESERVED/SOLD 처리 연동 (SKU 수량 단위)

---

### OrderHistory (주문 이력)
**책임:** 주문 상태 변경 이력 관리
- 하나의 주문번호에 대한 전체 진행 상황 기록
- 상태 변경 시마다 이력 적재 (타임스탬프 포함)
- 고객 문의 대응 및 운영 추적 용도

**주요 관계:**
- `Order` 에 속함 (N:1)

---

### Inventory (재고) ⭐ 핵심
**책임:** SKU별 상태별 재고 수량 관리 (V9, A-9)
- SKU당 1행 + **상태별 수량 칸**: `availableQty`(판매가능) / `reservedQty`(예약됨) / `inTransitQty`(이동중, 2차) / `unsellableQty`(판매불가)
- 상태 변경 = 칸 사이 수량 이동 (예: 주문 예약 → available -n, reserved +n)
- SOLD(판매완료)는 칸 없음 — 재고에서 빠져나간 수량, InventoryLog·OrderItem으로 추적
- 동시 주문/예약 시 초과 판매 방지 (동시성 제어 — @Version 또는 조건부 UPDATE, 구현 시 결정), 수량은 CHECK로 0 이상
- 물류센터 단일 가정 (서울) — 1차 온라인은 전국 배송, 2차 출장은 서울만 (우편번호로 판단)

**주요 관계:**
- `ProductOption` 과 1:1
- `InventoryLog` 로 변경 이력 관리
- `OrderItem` RESERVED/SOLD 연동
- `Reservation` RESERVED/IN_TRANSIT 연동 (2차)

---

### InventoryLog (재고 변경 이력)
**책임:** 재고 상태 변경 이력 관리
- AVAILABLE → RESERVED → IN_TRANSIT → SOLD, 검수 → AVAILABLE / UNSELLABLE 등 모든 수량 이동 기록 (append-only)
- 이전 상태, 새 상태, 수량, 사유(`결과_BY_원인` Enum), 관련 주문 ID(1차) / 예약 ID(2차) 포함
- 재고 불일치 발생 시 추적 용도

**주요 관계:**
- `Inventory` 에 속함 (N:1)

---

### Payment (결제) - Mock
**책임:** 결제 처리 및 상태 관리 (1차/2차 공통)
- PG(Toss Payments) Mock 기반 결제 처리
- 성공/실패/취소/환불 시나리오 처리
- IN_DELIVERY 이전 → 취소 / IN_DELIVERY 이후 → 환불 구분
- **1차**: 고객이 장바구니 → 주문 후 직접 결제
- **2차**: 스타일리스트가 bo-api로 구매 상품 확정 후 Payment 프로세스 트리거 (PDA 역할 대체)

**주요 관계:**
- `Order` 와 1:1

---

### Delivery (배송) - Mock
**책임:** 배송 상태 관리
- 배송업체 Mock 기반 상태 변경 시뮬레이션
- 반품 요청/회수 처리 — 배송 RETURNED는 회수 도착일 뿐, 재고/환불은 BO 반품 검수 때 처리 (1차)
- 배송완료 시각(`deliveredAt`) — 반품 가능 7일·구매확정 기준

**주요 관계:**
- `Order` 와 1:1

---

## 2차 오픈 도메인

### Stylist (스타일리스트)
**책임:** 스타일리스트 프로필 및 계정 관리
- 경력, 나이, 성별, 포트폴리오 이미지(S3) 등 프로필 정보 관리
- 고객이 예약 전 스타일리스트 프로필 조회 가능
- 등록/수정은 bo-api(MANAGER)만 가능
- **자체 계정 보유 (email + password)** — Admin과 별도 계정 체계
- bo-api에 Stylist 계정으로 로그인 → 담당 예약 조회 + 현장 결제 요청 (PDA 역할)
- Admin(MANAGER) 로그인과 동일한 구조 재사용, 접근 가능 엔드포인트만 분리
- **담당 매니저 고정** (`manager_id`, MANAGER 권한만) — 반납 지연 알림을 스타일리스트와 함께 받음. 소속 변경은 BO에서 수정
- 반납 확인(검수)은 스타일리스트가 아니라 센터 직원(BO)이 처리

**주요 관계:**
- `Admin`(MANAGER) 에 소속 (N:1)
- `StylistSchedule` 보유 (1:N)
- `Reservation` 에 배정

---

### StylistSchedule (스타일리스트 가능 일정)
**책임:** 스타일리스트 가능 일정 관리
- 스타일리스트별 예약 가능한 날짜/시간 관리
- `is_booked` (boolean)으로 슬롯 예약 여부 관리
- 예약 확정 시 is_booked = true 처리 (동시성 제어 필수 — 중복 예약 방지)
- 예약 취소 시 is_booked = false 복구

**주요 관계:**
- `Stylist` 에 속함 (N:1)
- `Reservation` 과 연결

---

### Reservation (예약)
**책임:** 스타일링 예약 생성 및 상태 관리
- 고객이 스타일리스트와 가능 일정을 선택하면 즉시 자동 확정 (PENDING 없음)
- 확정 시점에 StylistSchedule 슬롯 BOOKED + 찜 목록 기반 재고 RESERVED 처리
- IN_PROGRESS 이후 취소 불가
- 관리자(MANAGER) 취소 시 → CONFIRMED → CANCELLED + 알림(Mock)
- 들고 가는 옷: 찜 목록 중 등급별 최대 개수 선택 (일반 5벌 / VIP 10벌), 같은 SKU는 1벌만
- 고객 요청 메모(`requestMemo`) — 예약 시 선택 입력
- 출장비(`travelFee`) — 예약 시점 금액 저장 (기본 20,000원, VIP 1회 무료면 0), 현장 후불로 옷값과 합산 결제
- 무료 예약 취소: 24시간 전 고객 취소 / 회사 사정 취소 → 무료 기회 복구, 24시간 이내 고객 취소 → 소진

**주요 관계:**
- `Member` 가 신청
- `Stylist` 배정
- `StylistSchedule` 연결
- `Wishlist` 기반 상품 목록 참조
- `ReservationItem` 포함 (1:N) — 이 예약에 묶인 재고
- `Inventory` RESERVED/IN_TRANSIT 처리 (`ReservationItem` 경유)
- `Order` (FIELD) 생성 — 현장 판매 시 (1:N)

**현장 진행 (옛 StylingSession 역할을 Reservation이 맡음 — V6에서 `styling_session` 삭제):**
- 출장 시작(IN_PROGRESS) 시 `startedAt`, 현장 종료(COMPLETED) 시 `completedAt` 기록
- 스타일리스트가 bo-api로 옷별 구매/미구매 결정 (PDA 역할 대체)
  - 구매 → FIELD 주문 생성 → Payment(PENDING→SUCCESS) → 재고 IN_TRANSIT → SOLD
  - 결제 실패 → 주문/결제 FAILED 저장, 재고 IN_TRANSIT 유지
  - 미구매 → 주문 만들지 않음, 재고 IN_TRANSIT 유지
  - 결제 실패·미구매 → 센터 도착 후 BO 반납 확인(검수) → 정상: AVAILABLE / 불량: UNSELLABLE

---

### ReservationItem (예약 상품)
**책임:** 예약 ↔ 재고 연결 (1차 `OrderItem`과 같은 역할)
- 예약 확정 시 고른 옵션(SKU)마다 재고를 RESERVED로 잡고 이 행 저장 (`quantity`, SKU당 1벌 정책)
- 출발/취소/반납 확인/반납 지연 알림 시 처리할 옷을 이 테이블로 조회
- `soldQty`(현장 판매) / `returnedQty`(반납 확인)로 진행 기록 → 미반납 수량 = quantity - soldQty - returnedQty
  - 재고는 SKU 수량이라 "어느 옷이 돌아왔나"를 재고로 알 수 없으므로 예약 행에서 관리

**주요 관계:**
- `Reservation` 에 속함 (N:1)
- `ProductOption` 참조 (N:1) — 재고는 이 옵션의 Inventory 수량으로 처리

---


### OutboundApiLog (외부 API 요청 로그)
**책임:** 우리가 외부 Mock으로 보낸 API 요청 기록
- PG 결제 요청, 배송 요청, 알림 발송, 본인인증 요청 등 기록
- 요청/응답 값 저장으로 Mock API 디버깅 및 흐름 추적 가능
- 실패 시 원인 파악 용도
- 상세 필드는 ERD에서 정의

---

### InboundApiLog (외부 API 수신 로그)
**책임:** 외부 Mock에서 우리에게 들어온 콜백 기록
- 배송 상태 변경 콜백, 알림 수신, 스타일리스트 완료 알림 등 기록
- 추후 트래픽 증가 시 소스별(배송/스타일리스트/알림) 테이블 분리 확장 포인트
- 상세 필드는 ERD에서 정의

---

## 도메인 관계 요약

```
[1차 온라인 쇼핑몰]

Member ──── Wishlist ──────────────── Product ──── ProductHistory
  │                                      │
  │                                ProductOption(SKU) ──── Inventory ──── InventoryLog
  │                                      │
  ├──── Cart ──── CartItem ──────────────┤
  │                                      │
  └──── Order ──── OrderItem ────────────┘
          │
          ├──── OrderHistory
          ├──── Payment
          └──── Delivery


[2차 O2O 출장 스타일링]

Member ──── Reservation ──── Stylist ──── StylistSchedule
                │
                ├──── Wishlist (찜 목록 참조)
                ├──── ReservationItem ──── ProductOption(SKU) ──── Inventory (RESERVED / IN_TRANSIT 수량)
                └──── Order (FIELD, 현장 판매) ──── Payment
                         └── 결제 성공 시 Inventory IN_TRANSIT → SOLD (in_transit_qty -n)
```

---

## 도메인 경계 원칙
- 각 도메인은 자신의 상태만 직접 변경
- 도메인 간 상태 변경은 Service 레이어에서 조율
- 1차(온라인)와 2차(출장) 도메인은 명확히 분리하되, Inventory는 공통으로 사용
- 상품 현재 값은 `Product` 한 곳에만 — `ProductHistory`는 변경 전 값만 쌓음 (수정/삭제 없음)
- 재고 상태 변경 시 `InventoryLog`를 반드시 함께 저장
