# 설계 결정 근거 (Design Decisions)

> 이 프로젝트에서 내린 설계 결정들의 근거를 기록합니다.
> "왜 이렇게 했는지"를 나중에도 명확히 설명할 수 있도록 정리합니다.

---

## 의도적으로 실무와 다르게 간 것들

| 항목 | 실무 | 이 프로젝트 | 근거 |
|------|------|------------|------|
| PG 연동 | 실제 Toss Payments API | Mock 시뮬레이션 | 외부 의존성 없이 결제 흐름 자체에 집중 |
| 배송 연동 | 실제 배송사 API | Mock 시뮬레이션 | 배송 상태 전이 흐름 집중 |
| 본인인증 | 실제 PASS/KCB API | Mock | 핵심 비즈니스 로직에 집중 |
| 알림 | 실제 FCM/SMS 발송 | Mock 로그 처리 | 알림 인프라 없이 흐름만 구현 |
| 물류센터 | 다중 센터 관리 | 단일 센터(서울) 가정 | TRANSFER 흐름 단순화 |
| 출장 지역 | 센터별 서비스 권역 | 서울만 (우편번호 01~08) | 센터 1곳에서 이동 가능한 범위로 제한. 1차 온라인은 택배라 전국 |
| ORM | JPA + QueryDSL, 복잡 통계는 MyBatis 혼용 | 순수 JPA로 시작 → 필요 시 QueryDSL → MyBatis | JPA 숙련 + 필요에 따른 단계적 도입 |

---

## 실무 수준 그대로 가져간 것들

| 항목 | 근거 |
|------|------|
| SKU 단위 재고 (상품+컬러+사이즈) | product_option 1행 = SKU 1개, 재고는 SKU당 1행 + 상태별 수량 칸 (아래 상세 참고) |
| 재고 동시성 제어 | 동시 주문 시 초과 판매 방지 — @Version 또는 조건부 UPDATE(`WHERE available_qty >= n`), 구현 시 결정 |
| AES256 + BCrypt 암호화 | 개인정보보호법 기준 — 전화번호(양방향)/비밀번호(단방향) 구분 |
| 상품 변경 이력 (ProductHistory) | 변경 전 값을 쌓는 append-only 이력 — 가격 분쟁 시 운영 기준 확인 |
| 상태별 재고 수량 | AVAILABLE/RESERVED/IN_TRANSIT/UNSELLABLE 수량 칸 + SOLD는 로그로 추적 — 상태 흐름과 수량을 같이 관리 |
| 금액 BigDecimal + DECIMAL(15,2) | 원 미만 계산·반올림 오차 방지, 비교는 compareTo |
| 작성자/작성일자/수정자/수정일자 | 모든 테이블 공통 (이력 테이블은 작성자/작성일자만) — JPA Auditing 자동 기록 |
| Audit 필드 분리 | BaseEntity/BaseLogEntity — append-only 의도 명확화 |
| API 로그 분리 | OutboundApiLog/InboundApiLog — 관심사 분리 |
| Enum + 한글 설명 | 타입 안정성 + 의미 명확화 |
| 단방향 연관관계 | 복잡도 감소, 필요 시 양방향 확장 가능 |
| ALL LAZY | N+1 문제 명시적 제어 |

---

## 주요 결정 상세

---

### 재고 단위 — SKU 1행 + 상태별 수량 칸 (V9, A-9)

**구조:**
- SKU = 상품 + 컬러 + 사이즈 → `product_option` 1행
- 재고는 SKU당 1행: `available_qty` / `reserved_qty` / `in_transit_qty`(2차) / `unsellable_qty`
- SOLD(판매완료)는 수량 칸 없음 — 나간 재고는 inventory_log와 order_item으로 추적
- 각 수량은 CHECK 제약으로 0 이상 보장

**처음 설계 → 바꾼 이유:**
- 처음엔 "SKU 없이 단일 상품, 옷 1벌 = 재고 1행 + 상태 칸"이었다.
- 옷 쇼핑몰은 인기 상품 하나에 컬러 × 사이즈별로 수천~수만 장 → 1벌 1행이면 행이 폭증하고,
  "M 사이즈 몇 장 남았나?"도 매번 COUNT 집계가 필요하다.
- 같은 SKU 옷은 서로 구별할 필요가 없으므로(바코드 개별 추적 불필요) 수량으로 충분하다.

**상태 변경 = 수량 이동:**
- 주문 예약: available_qty -n, reserved_qty +n (1차/2차 공통)
- 출장 시작: reserved_qty -n, in_transit_qty +n (2차)
- 판매: reserved_qty 또는 in_transit_qty -n (SOLD는 칸 없이 빠져나감)
- 반품/반납 검수: 정상 → available_qty +n / 불량 → unsellable_qty +n
- 매번 inventory_log에 (이전 상태, 새 상태, 수량, 사유, order_id/reservation_id) 기록

**2차 출장과의 관계:**
- 어떤 옷을 몇 벌 가져갔는지는 reservation_item(option_id, quantity, sold_qty, returned_qty)으로 관리
- 미반납 수량 = quantity - sold_qty - returned_qty
- 같은 SKU는 1벌만 (BusinessPolicy.FIELD_MAX_PER_SKU) — 같은 옷 추가 구매는 온라인 주문 안내

**면접 포인트:**
- "옷 한 벌씩 추적 안 해도 되나?" → 같은 SKU는 구별할 필요가 없고, 원인 추적은 로그(수량 + 주문/예약 ID)로 충분
- 확장 포인트: 개별 추적이 필요하면(고가 상품, RFID) 그때 개별 재고 테이블 추가

---

### 회원 스펙 정보 (height, weight, topSize, bottomSize)

**설계:**
회원가입 시 선택 입력 (nullable).
2차 예약 신청 시 ReservationService에서 필수 여부 체크.

**근거:**
DB 컬럼을 nullable로 두고 비즈니스 규칙은 Service 레이어에서 처리.
가입 시 강제하지 않고 2차 서비스 사용 시점에 안내하는 UX가 자연스럽다.
선호 스타일은 별도 컬럼으로 관리하지 않고, 고객의 찜 목록에서 스타일리스트가 자연스럽게 파악하는 방식으로 설계했다.
(찜 목록 = 단순 관심 저장이 아니라 스타일리스트의 고객 취향 파악 도구)

---

### 재고 상태 기반 관리 (AVAILABLE/RESERVED/IN_TRANSIT/SOLD/UNSELLABLE)

**실무에서는:**
수량 칸 하나만 줄이는 방식도 많이 사용.

**이 프로젝트에서는:**
상태 + 수량 — SKU당 1행에 상태별 수량 칸(available/reserved/in_transit/unsellable)을 두고, 상태가 바뀌면 칸 사이로 수량을 옮긴다 (위 "재고 단위" 참고).

**근거:**
수량 칸 하나만 줄이면 결제 대기 중인 재고, 출장 나간 재고, 불량 재고가 구분되지 않아 상태 추적이 어렵다.
RESERVED로 선점 → 배송 시작 시 SOLD 전환으로 흐름이 명확하고, 검수 불량은 UNSELLABLE(판매불가)로 따로 모인다.

**SOLD 시점을 배송 시작으로 정한 이유 (1차):**
주문 취소 불가(IN_DELIVERY 이후), 결제 취소/환불 구분(IN_DELIVERY 기준)과 같은 시점이라 세 도메인의 경계가 하나로 맞는다.
배송 전 취소는 RESERVED → AVAILABLE(`release()`) 하나로 처리되고, SOLD를 되돌리는 흐름은 반품 하나뿐이다.
- 결제 완료 시 SOLD: 배송 전 취소 때 SOLD를 되돌려야 해서 되돌리는 흐름이 반품 외에 하나 더 생김
- 배송 완료 시 SOLD: 이미 트럭에 실린 옷이 RESERVED로 남고, 취소 불가인데 판매 확정이 아닌 모순
2차 현장 판매도 고객에게 건네는 순간 SOLD라서 "옷이 고객 쪽으로 넘어가는 순간 = SOLD"로 1차/2차 설명이 통일된다.
2차 출장 서비스의 물리적 이동을 IN_TRANSIT으로 자연스럽게 표현할 수 있다.

**상태명 네이밍 근거:**
- HOLD 대신 RESERVED: "선점됨"보다 "예약됨"이 비즈니스 의도를 더 명확히 표현
- TRANSFER 대신 IN_TRANSIT: 물리적 이동 중임을 더 직관적으로 표현

---

### IN_TRANSIT이 2차 전용인 이유

1차는 Delivery 테이블이 배송 상태를 담당 → 재고는 RESERVED→SOLD로 단순화.
2차는 스타일리스트가 상품을 물리적으로 들고 이동 → Inventory에서 IN_TRANSIT으로 추적.
IN_TRANSIT 중 예약 취소 불가. 미구매 재고는 센터 도착 후 BO 반납 확인(검수) → 정상: AVAILABLE / 불량: UNSELLABLE.
가는 중/돌아오는 중은 별도 상태 없이 예약 상태(IN_PROGRESS / COMPLETED)로 구분.
반납 지연은 배치가 해당 스타일리스트 + 담당 매니저에게 알림만 보냄 (실물 확인이 필요하므로 자동 상태 변경 안 함).
UNSELLABLE 이후 처리(세탁/수선/폐기), 분실 처리는 확장 포인트.

### 결제대기 만료 — 1차 전용, 주문 기준

**기준:** 재고 RESERVED가 아니라 주문 PENDING 15분 초과.
RESERVED는 결제 대기뿐 아니라 1차 결제 완료 후 배송 전, 2차 예약 확정 후 출장 전에도 쓰인다. 재고 기준으로 풀면 정상 재고까지 풀린다.
2차는 예약 시 결제가 없으므로 만료 개념 자체가 없다.

**시간:** 화면 타이머 10분(안내) / 서버 15분(판단). 화면은 강제 종료·시계 차이·API 직접 호출을 막지 못하므로 판단은 서버가 한다.

**동시 처리:** 결제와 배치가 같은 주문을 동시에 바꿀 수 있어 먼저 바꾼 쪽만 성공하게 한다.
`orders`에 `@Version` 낙관적 락을 둔다 (재고와 같은 방식). 늦게 저장하는 쪽이 예외를 받아 결제는 환불, 배치는 건너뛴다.
벌크 UPDATE는 @Version을 확인하지 않으므로 배치는 주문을 하나씩 엔티티로 변경한다.
늦게 온 PG 성공은 전액 환불. 주문을 되살리는 방식은 끝 상태 예외 전이 + 부분 재고 문제로 확장 포인트로 둔다.

---

### 결제 실패 처리 — 롤백 대신 정상 저장 (1차)

> 2차 현장 결제 실패는 저장 방식은 같고 재고만 다름 → 아래 "2차 현장 판매" 참고 (release() 안 함, IN_TRANSIT 유지)

**결정:** 결제 실패는 예외로 롤백하지 않고, 실패 결과를 행으로 **정상 저장(커밋)**한다. 재고는 `release()`로 직접 되돌린다.

```
[트랜잭션 1] 주문 생성 요청  → 재고 RESERVED + Order PENDING          (커밋 완료)
[트랜잭션 2] 결제 요청 pay() → PG 호출 → 실패
                              → Payment FAILED (fail_code, fail_message)
                              → Order FAILED + OrderHistory
                              → inventory.release()  RESERVED → AVAILABLE
                                 (InventoryLog reason: RELEASED_BY_ORDER_FAIL)
                              → 커밋
[별도 트랜잭션] outbound_api_log ← PG 요청/응답 원문
```

**롤백(옛 설계)을 버린 이유:**
1. **재고가 안 풀린다** — 주문 생성과 결제는 요청·트랜잭션이 따로다. 결제 트랜잭션을 롤백해도 트랜잭션 1에서 커밋된 RESERVED는 그대로라, 15분 만료 배치까지 그 옷을 아무도 못 산다. ("롤백되면 자동 복구"는 주문+결제가 한 트랜잭션이던 예전 가정)
2. **기록이 사라진다** — 카드 거절은 시스템 오류가 아니라 정상적인 업무 결과다. 남겨야 CS("왜 결제가 안 됐죠?")와 원인 분석이 된다.
3. **일관성** — 결제대기 만료도 FAILED 저장 + release()로 정했다. 같은 실패를 같은 방식으로 처리한다.

**실패 종류 — "돈이 빠졌는지 확실한가"로 나눈다:**

| 종류 | 예시 | 돈이 빠졌나 | 처리 | fail_code |
|------|------|------------|------|-----------|
| PG 거절 | 도난카드, 한도초과, 잔액부족, 비밀번호 오류 | 안 빠짐 (확실) | 바로 FAILED + release() | PG 에러코드 그대로 |
| 전송 실패 | PG 서버 연결 거부 | 안 빠짐 (확실) | 바로 FAILED + release() | `PG_CONNECTION_FAILED` |
| 응답 없음 | 타임아웃 | **모름** | 망취소 → FAILED + release() | `PG_TIMEOUT` |

- **망취소**: 결과를 모르는 거래를 PG에 "취소해 달라"고 요청해 확실히 "안 빠진" 상태로 만드는 것.
  타임아웃을 바로 실패 처리하면 PG에선 승인됐는데 주문은 FAILED, 옷은 다른 고객에게 팔리는 사고가 난다.
  A-1의 "늦게 온 PG 성공은 환불"과 같은 생각 — 애매하면 돈을 돌려주는 쪽으로.
- 망취소마저 실패하면 관리자가 확인할 수 있게 로그/알림을 남긴다.
- 확장 포인트: PG 거래 조회 API로 우리 DB와 맞춰보는 배치(대사, reconciliation).

**실패 사유를 두 군데에 남기는 이유:**
- `payment.fail_code` / `fail_message` (V5) — 정리된 사유. BO에서 주문 보고 바로 확인.
- `outbound_api_log` — PG와 주고받은 원문. 개발자 디버깅용, 사유 필드에 담기 어려운 상세 정보까지.
- `fail_code`는 Enum이 아니라 **문자열**: PG 에러코드는 수십 개이고 PG사마다 다르며 추가될 수 있다. Enum으로 막으면 모르는 코드가 올 때 저장이 실패한다. PG가 코드를 못 주는 경우(전송 실패/타임아웃)만 우리 코드를 쓴다.
- API 로그는 결제 트랜잭션이 예상 못 한 오류로 롤백돼도 남아야 하므로 별도 트랜잭션(`REQUIRES_NEW`)으로 저장한다. 장애 상황일수록 로그가 필요하다.

**재시도 없음:**
주문 1건당 결제 1건(`payment.order_id` UNIQUE). 실패하면 주문은 FAILED(끝 상태)이고, 다시 사려면 새 주문을 만든다.
실제 쇼핑몰처럼 같은 주문으로 다른 카드 재결제를 허용하면 주문당 Payment가 여러 행이 되고 실패하는 동안 재고가 계속 묶여서, 확장 포인트로 둔다.

**구현 시 결정 (사용자 담당):**
- 실패를 예외로 던지면 `@Transactional`이 FAILED 저장까지 롤백한다 → 실패를 결과값으로 받을지, 예외를 잡아서 처리할지
- PG 호출을 트랜잭션 안/밖 어디에 둘지 (안에 두면 타임아웃 동안 DB 커넥션을 잡고 있음)
- Payment 행을 PG 호출 전(PENDING)에 만들지, 결과를 받은 뒤 만들지

---

### 2차 현장 판매 — 별도 흐름 + 주문 유형 구분 + styling_session 삭제

> 2차 전용. 문서에 "1차 createOrder()/결제 흐름 재사용"이라고만 적혀 있었는데, 1차 코드는 온라인 전제라 현장에 맞지 않는 곳이 5군데 있었다.

**현장 흐름 (확정):**
```
예약 IN_PROGRESS (startedAt 기록, 재고 RESERVED → IN_TRANSIT, 옷이 스타일리스트 차에 실림)
  │
  ├ 고객이 입어봄 → 스타일리스트가 bo-api(PDA 역할)로 옷별 결정
  │    ├ 구매 → FIELD 주문 생성(PENDING) → 결제
  │    │         ├ 성공 → 주문 PAID(끝) + 재고 IN_TRANSIT → SOLD (SOLD_BY_FIELD_SALE)
  │    │         └ 실패 → 주문/결제 FAILED + fail_code, 재고 IN_TRANSIT 유지
  │    └ 미구매 → 주문 안 만듦, 재고 IN_TRANSIT 유지
  │
예약 COMPLETED (completedAt 기록)
  │
  └ 센터 복귀 → BO 반납 확인(검수) → 정상 AVAILABLE / 불량 UNSELLABLE   (결제 실패·미구매 옷)
```

**① 현장 주문은 1차와 별도 메서드**
- 문제: 1차 `createOrder()`는 `reserve()`(AVAILABLE만 허용)를 부르고, `sell()`은 RESERVED→SOLD. 현장 옷은 IN_TRANSIT이라 둘 다 실패한다.
- 결정: 현장 주문 생성은 재고를 **새로 잡지 않는다** — 이미 이 예약에 묶여 차에 실린 옷이다. 대신 "이 예약의 `reservation_item`에 있고, 아직 팔리지도 반납되지도 않은 수량(`quantity - sold_qty - returned_qty`) 안의 옷"인지 검증한다.
- 결제 성공 시 IN_TRANSIT → SOLD. "옷이 고객 손에 넘어가는 순간 = SOLD"(1차는 배송 시작) 원칙과 같다.
- 1차 메서드에 `if (현장이면)` 분기를 넣지 않은 이유: 상태 전이 규칙이 메서드마다 하나로 명확해야 재고 꼬임을 막을 수 있다.

**② 현장 결제 실패 — 저장은 1차와 같고, 재고만 다르다**
- 1차: FAILED 저장 + `release()` → AVAILABLE.
- 2차: FAILED 저장(사유 포함)까지 같고, **`release()` 하지 않는다.** AVAILABLE이 되면 아직 차에 있는 옷이 온라인에서 팔린다.
- 재고는 IN_TRANSIT 그대로 → 미구매 옷과 똑같이 센터 반납 검수를 거친다.
- 다른 카드로 다시 결제하려면 현장 주문을 새로 만든다 → "주문 1건 = 결제 1건"(`payment.order_id` UNIQUE) 유지. 그래서 예약 1건에 현장 주문이 여러 건(FAILED 몇 개 + PAID)일 수 있다.

**미구매 ≠ 결제 실패 (구분 이유):**

| 경우 | 뜻 | 주문 | 결제 | 재고 |
|------|----|------|------|------|
| 구매 | 사기로 함 + 결제 성공 | FIELD PAID | SUCCESS | IN_TRANSIT → SOLD |
| 결제 실패 | 사려 했는데 카드가 안 됨 | FIELD FAILED | FAILED + 사유 | IN_TRANSIT 유지 |
| 미구매 | 입어봤는데 안 삼 | 없음 | 없음 | IN_TRANSIT 유지 |

- 미구매를 "결제 실패(사유: 고객 변심)"로 기록하면, 결제를 시도하지도 않았는데 가짜 주문·결제가 생기고 결제 실패 통계(카드 거절률)가 오염된다. A-4에서 실패 사유를 정확히 남기기로 한 의도와 반대.
- "반품"도 아니다 — 반품은 산 뒤에 돌려주는 것.
- 미구매는 따로 저장하지 않는다: `reservation_item`에 있는데 이 예약의 PAID 현장 주문에 없는 옷 = 미구매. 미구매 사유 통계(사이즈/디자인 등)는 확장 포인트.

**③ 주문 유형 구분 — `orders.order_type` (ONLINE / FIELD) + `reservation_id`**
- 문제: 1차 주문 흐름(결제 → 상품준비 → 배송 → 배송완료)은 배송 전제. `orders`만 봐서는 온라인/현장 구분이 안 되고, 1차 결제대기 15분 만료 배치가 현장 주문까지 건드릴 수 있었다.
- 결정: `order_type` 추가, 만료 배치는 `ONLINE`만 대상. FIELD는 `reservation_id`로 출장 예약과 연결.
- 이름을 `OFFLINE`이 아니라 `FIELD`로 한 이유: "오프라인 매장 방문 스타일링"은 범위에서 제외한 항목이라 혼동 방지.
- 별도 `field_order` 테이블로 나누지 않은 이유: 결제(Payment)·주문상품(OrderItem)·이력(OrderHistory)을 그대로 재사용하기 위해. 차이는 상태 흐름의 길이뿐이다.

**④ 현장 판매 반품 불가 (확장 포인트)**
- FIELD 주문은 `PENDING → PAID`에서 끝. 배송 관련 상태와 반품 상태를 쓰지 않는다.
- 입어보고 산 것이고, 반품까지 넣으면 인도완료 상태·반품 흐름·SOLD 재고 검수가 추가되어 핵심 흐름이 흐려진다.
- 확장 시: "결제 후 7일 이내 반품" 등. 반품 재고 검수는 1차 반품 검수 방식(아래 "반품/반납 검수 통일")을 그대로 재사용.
- 실서비스라면 방문판매에 적용되는 법적 청약철회(구매 취소 권리) 검토가 필요한 영역 — 포트폴리오 범위 밖으로 명시.

**⑤ `styling_session` 삭제 → `reservation.started_at` / `completed_at`**
- 예약 1건 = 세션 1건(UNIQUE)이고, 칸은 시작/완료 시각뿐. 진행 상태는 `reservation.status`가 이미 관리 → 중복.
- 시각 두 칸만 `reservation`으로 옮기고 테이블 삭제(V6 `DROP TABLE`, 기존 V1은 수정하지 않음). 현장 판매 기록은 FIELD 주문이 맡는다.
- `completed_at`은 꼭 필요했다: 반납 지연 알림 배치의 "완료 후 24시간" 기준인데 기존엔 어디에도 없었다 (`updated_at`은 다른 수정에도 바뀌어 기준이 안 됨).

---

### 예약 ↔ 재고 연결 — reservation_item

재고는 1차/2차가 같이 쓰므로 SKU당 1행의 상태별 수량 칸으로 통합 관리하고, 진행 단계는 1차 주문(`orders.status`) / 2차 예약(`reservation.status`)이 각자 관리한다.
둘을 잇는 연결이 1차는 `order_item`, 2차는 `reservation_item`.
연결이 없으면 "이 예약에 어떤 옷이 묶였는지" 알 수 없어 출발/취소/반납 확인 대상을 찾을 수 없다.
- `inventory.reservation_id` 칸 방식은 현재 보유자만 알고 이력이 사라지며, 1차와 구조가 달라져 제외
- `inventory_log`로 찾는 방식은 이력 테이블로 현재 상태를 찾는 것이라 느리고 실수하기 쉬워 제외

`sold_qty` / `returned_qty`(V9)를 둔 이유: 재고가 SKU 수량이라 "어느 옷이 돌아왔나"를 재고 행으로 알 수 없다.
예약 행마다 가져간 수량(quantity) 중 팔린 수량과 반납 확인된 수량을 남겨, 미반납 수량(`quantity - sold_qty - returned_qty`)으로 반납 확인·지연 알림 대상을 찾는다.
(CHECK: sold_qty + returned_qty ≤ quantity)

### 반품/반납 검수 통일 — 1차 반품도 검수 후 재고 처리

**문제:** 2차 출장 반납은 센터 검수(정상 AVAILABLE / 불량 UNSELLABLE)를 거치는데, 1차 택배 반품은 회수되면 바로 AVAILABLE이었다.
고객이 망가뜨린 옷도 바로 다시 판매되고, 1차/2차 기준이 달랐다.

**결정 (1차):**
- 택배 회수 도착(배송 RETURNED)은 "센터 도착"일 뿐 → 주문/재고/환불은 그대로
- 센터 직원이 BO에서 검수 → 정상 SOLD→AVAILABLE / 불량 SOLD→UNSELLABLE + 주문 RETURNED + 환불
- 검수 대기 상태를 새로 만들지 않음 — "배송 RETURNED + 주문 RETURN_REQUESTED"로 판단 (2차가 미반납 수량 > 0으로 판단하는 것과 같은 방식)
- 환불은 검수 후 (먼저 환불하면 불량일 때 되돌릴 수 없음). 불량이어도 환불 — 고객 과실 판단/반품 거절은 핵심 흐름을 흐려 확장 포인트
- 반품 지연 알림 없음 — 택배사가 회수하므로, 회사 직원이 옷을 들고 있는 2차와 다름

**1차/2차 맞춘 것 / 다른 것:**
- 같음: 센터 직원 검수, 입력값(정상/불량), 결과 상태(AVAILABLE/UNSELLABLE), 재고 처리 로직 공유 가능
- 다름: 출발 상태(1차 SOLD / 2차 IN_TRANSIT), 환불·주문 상태 변경(1차만), 지연 알림(2차만)
- reason 설명은 원인만 짧게 — 결과 상태는 InventoryLog previous/new_status에 이미 있음. "반품"(1차, 산 걸 돌려줌) / "반납"(2차, 안 산 옷이 돌아옴)으로 1차/2차 구분

### 2차 반납 확인 주체와 지연 알림 대상

**반납 확인은 센터 직원(BO):** 옷을 가진 스타일리스트가 직접 "반납 완료"를 누르면, 실제로 안 가져왔는데 AVAILABLE이 되어
실물 없는 재고가 온라인에서 팔릴 수 있다. 넘겨주는 사람과 확인하는 사람을 분리한다.

**지연 알림은 스타일리스트 + 담당 매니저:** 옷을 가진 사람(스타일리스트)이 해결해야 하고, 관리 책임자(매니저)도 알아야 한다.
- 담당 매니저는 `stylist.manager_id`(V7)로 스타일리스트마다 고정. 고객이 스타일리스트를 고르면 매니저는 자동으로 따라온다.
- 매니저 전원에게 보내지 않는 이유: 실무에서는 팀(소속) 단위로 관리하고, 전원 알림은 책임자가 불분명해진다.
- 지역 테이블(강남/잠실 등)은 두지 않음: 우편번호→지역 변환, 지역 밖 예약 제한 등 핵심(재고 흐름)과 무관한 기능이 늘어남.
  지역별 운영은 "강남 a,b,c → 매니저 김" 같은 소속 데이터로 표현.
- 확장 포인트: 단계별 알림(24시간 스타일리스트 → 48시간 매니저), 지역 관리, 소속 변경 이력

### VIP 혜택 / 출장비 / 구매확정 (A-8)

**문제:** VIP 혜택이 "출장 1회 무료"였는데 출장비 개념이 어디에도 없었다. 누적 구매금액을 언제 더하고 빼는지, 반품 가능 기간도 없었다.
들고 가는 옷 개수에도 제한이 없어서 찜이 많으면 그만큼 RESERVED로 묶여 온라인에서 못 팔았다.

**① 출장비 20,000원 — 현장 후불 (2차)**
- 선결제를 택하지 않은 이유: 결제 전까지 슬롯·재고를 잡아 둘 결제대기 상태 + 만료 배치가 다시 필요해 "즉시 확정" 구조가 깨지고, 취소마다 환불이 생긴다.
- 출장 끝날 때 고른 옷 + 출장비를 FIELD 주문 1건으로 **한 번에 결제** (고객 결제 1회). 별도 출장비 주문 유형은 두지 않음.
  - 산 옷이 없으면 출장비만, 출장비 0원(VIP 무료)이고 산 옷도 없으면 주문 없음. 예약 1건당 PAID 현장 주문 최대 1건.
- 금액은 domain 모듈 `BusinessPolicy` 상수, 예약 시점 금액을 `reservation.travel_fee`에 저장 → 정책 금액이 바뀌어도 기존 예약 영향 없음.
- 정책 값 위치: yml은 환경(개발/운영)마다 다른 값용이라 제외 + fo-api yml이면 bo-api/batch가 못 봄 → domain `BusinessPolicy`에 모음 (VIP 기준, 결제 만료 15분, 반품 7일, 출장비, 무료 복구 24시간, 반납 지연 24시간). 등급별 값(옷 개수)은 `MemberGrade`.
  실무에서 운영자가 바꾸는 금액은 DB 정책 테이블 + BO 수정 + 변경 이력 → 확장 포인트.
- 약점: 직전 취소를 막기 어려움 → 일반회원 취소 수수료는 확장 포인트.

**② VIP 출장비 1회 무료 (회원당 1회, `member.free_travel_used`)**
- 예약 시점 등급으로 판정. 무료 예약 취소 시 출장 24시간 전 고객 취소·회사 사정 취소 → 복구 / 24시간 이내 고객 취소 → 소진 (스타일리스트 일정을 이미 비워둠).
- 조회로 판단하지 않고 컬럼을 둔 이유: 취소 시점에 따라 복구 여부가 달라져 조회 조건이 복잡해짐.
- 동시 무료 예약 → `false → true`가 한 번만 성공해야 함 (조건부 UPDATE 또는 락).

**③ 들고 가는 옷 개수: 일반 5벌 / VIP 10벌** — `MemberGrade.maxStylingItems`. 혜택이 핵심 로직(재고 RESERVED)과 바로 연결되고, 재고가 너무 오래 묶이는 문제도 막는다.

**④ 반품 가능 7일 + 구매확정 후 누적 반영 (1차)**
- 배송완료(`delivery.delivered_at`) 후 7일 — 전자상거래법 청약철회 기간과 동일. 지나면 batch가 PURCHASE_CONFIRMED(구매확정).
- 누적은 구매확정 때만 더함 → 반품으로 빼는 일이 없고 VIP 강등도 없음. (결제/배송 시점에 더하면 반품마다 차감 + 강등 처리 필요)
- 2차 FIELD는 반품 불가라 PAID 즉시 반영. 출장비는 누적에서 제외 (상품 구매만).
- 고객 안내는 API 응답의 "반영 예정 금액"으로 → 화면에서 "7일 뒤 반영됩니다".
- 용어: 1차는 업계 표준 "구매확정", 2차 스타일리스트 입력은 겹치지 않게 "현장 결제"로 통일.

### 2차 출장을 서울로 한정한 이유

센터가 서울 1곳이라 스타일리스트가 옷을 들고 이동할 수 있는 범위가 제한된다.
1차 온라인은 택배라 전국 대상이지만, 2차는 출장지 우편번호(앞 두 자리 01~08)로 서울 여부를 판단해 예약을 받는다.
주소 문자열("서울시"/"서울특별시")은 표기가 달라 깨지기 쉬워 우편번호를 택했다. 1차 Delivery의 zip_code와도 구조가 같다.
확장 포인트: 지역 확대(예: 경기도) 시 서울 센터로 커버할지, 센터를 추가할지(재고/스타일리스트에 센터 연결, 센터 간 반납 허용 등)는 추후 결정.

---

### ProductHistory — append-only 이력 로그

**설계:**
- Product: 현재 상품 정보(name, price 등) 직접 보유
- ProductHistory: 변경 전 값을 INSERT하는 append-only 이력 로그

**변경 시 흐름:**
1. 현재 Product.name/price → ProductHistory에 INSERT (변경 전 값 보존)
2. Product UPDATE (새 값으로)

**ProductHistory 존재 이유:**
OrderItem은 고객이 결제한 시점의 진실(고객 기준).
ProductHistory는 상품 가격이 실제로 언제 변경됐는지의 운영 기준.
고객 분쟁 시("이벤트 기간에 10,000원이었는데 왜 나는 12,000원이냐") 두 데이터를 교차 확인해 진실을 가릴 수 있음.

**isCurrent 제거 근거:**
ProductHistory는 전부 변경 전 값(과거)이므로 isCurrent가 의미 없음.
현재 값은 Product에 있으므로 필터 없이 직접 조회 가능.

---

### Member + MemberProfile 분리

**설계:**
- Member: 인증/계정/비즈니스 정보 (email, password, grade, totalPurchaseAmount 등)
- MemberProfile: 스타일링 스펙 정보 (height, weight, topSize, bottomSize)

**근거:**
Member는 로그인, 주문, 등급 관리 등 전반에 걸쳐 항상 함께 조회되는 데이터.
스타일링 스펙 정보는 2차 O2O 출장 서비스에서만 필요하고, 성격이 명확히 다름.
같은 Member 테이블에 두면 1차 서비스에서도 불필요한 컬럼이 항상 로드됨.
"성격이 다른 데이터만 최소 분리"하는 원칙으로 MemberProfile을 별도 테이블로 분리.

**모놀리식에서 나머지를 합친 이유:**
grade, totalPurchaseAmount는 주문할 때마다 같이 쓰이는 데이터라 JOIN 없이 바로 조회하는 게 유리.
MSA 전환 시에는 Auth 서비스 / Customer 서비스 / Profile 서비스로 자연스럽게 분리 가능.

---

### 조회 기술 — 순수 JPA로 시작, 필요할 때 단계적으로 추가

**결정:** 순수 JPA(Spring Data JPA + @Query JPQL)로 시작한다.
- 1차 핵심 흐름(주문·재고·결제)은 쓰기 중심이라 JPA만으로 충분
- 복잡한 조회는 JPQL fetch join으로 N+1(쿼리 N+1번 발생 문제)을 직접 제어

**확장 순서 (실제 필요가 생길 때만):**
1. 동적 조건 검색(BO 주문/예약 필터, 기간 검색) → QueryDSL
   - 도입 시점에 원본(`com.querydsl` 5.x, 유지보수 느림)과 OpenFeign 포크(`io.github.openfeign.querydsl`) 중 그때 상황 보고 선택
2. QueryDSL로도 표현하기 어려운 통계/리포트 → MyBatis (조회 전용)
   - MyBatis는 영속성 컨텍스트를 거치지 않으므로 쓰기는 JPA, 조회만 MyBatis로 역할 분리

**이유:** MyBatis는 실무 경험이 있지만 JPA는 단련이 필요해서, 먼저 JPA로 끝까지 해 보고
불편이 실제로 생긴 지점에서만 도구를 추가한다 (미리 도입하지 않음).

---

### 연관관계 — 묶음 안은 객체 참조, 밖은 ID 참조

**결정:** 전부 `@ManyToOne`으로 엮지도, 전부 ID로 두지도 않고 기준을 정해 섞었다.

**기준 — "이게 저것 없이 따로 존재할 수 있나?"**
- **객체 참조(`@ManyToOne`/`@OneToOne`, LAZY)**: 생명주기가 붙어 있고(부모와 같이 생기고 부모 없이 의미 없음), 거의 항상 같이 쓰며, 자식 → 부모 방향일 때
  - OrderItem → Order, CartItem → Cart, ReservationItem → Reservation(2차), MemberProfile → Member, ProductOption → Product
- **ID 참조(`Long xxxId`)**: 하나라도 해당하면
  - 각자 따로 살아감 (Order → Member)
  - 다른 업무 영역 (Payment/Delivery → Order, 주문 상품 → ProductOption)
  - 이력/로그 (InventoryLog, OrderHistory 등)
  - 락이 걸리는 대상 (Inventory, StylistSchedule — 엮인 객체가 같이 로딩되면 락 범위·조회 비용이 커짐)

**이유:**
- 전부 객체로 엮으면 어디서든 그래프를 타고 이동할 수 있지만, N+1·프록시·LazyInitializationException을 모든 곳에서 신경 써야 한다.
- 전부 ID면 단순하지만, 주문 상세처럼 항상 같이 보는 데이터도 매번 따로 조회해야 한다.
- 묶음(애그리거트) 경계를 기준으로 나누면 꼭 필요한 곳에서만 fetch join을 쓰고, 나머지는 경계가 명확해진다.

**면접 포인트:**
- "왜 어떤 건 객체고 어떤 건 ID인가?" → 생명주기·사용 빈도·업무 영역·락 대상 4가지 기준으로 설명
- 부모 쪽 컬렉션(`Order.items`)은 두지 않음(단방향) — 컬렉션 fetch join + 페이징 문제를 피하고, 필요해지면 그때 추가

### 서비스 아키텍처 — OrderService 오케스트레이터 패턴

**설계:**
OrderService가 주문 흐름 전체를 제어하는 오케스트레이터 역할.
InventoryService, PaymentService, DeliveryService는 각자의 책임만 처리하고 OrderService가 흐름을 조율.

**흐름:**
```
OrderService
  → InventoryService.reserve()    // 재고 AVAILABLE → RESERVED (SKU 수량)
  → PaymentService.pay()          // 결제
  → DeliveryService.prepare()     // 배송 준비
  → OrderHistory 기록
```

**근거:**
주문 흐름(재고 → 결제 → 배송)의 전체 맥락이 OrderService에 집중되어 있어 흐름 파악이 용이.
실무 모놀리식 구조에서는 오케스트레이터 패턴이 일반적.
MSA 전환 시 오케스트레이터를 별도 서비스로 분리하거나 Saga 패턴으로 확장 가능.

---

### 낙관적 락 선택 (@Version)

비관적 락(SELECT FOR UPDATE)은 DB 레벨 잠금으로 성능 저하가 있다.
주문/결제 vs 만료 배치, 일정 중복 예약은 충돌이 드문 경우라 낙관적 락이 적합하다.
충돌 시 OptimisticLockException → 재시도 또는 실패 처리.
재고(SKU 수량)는 인기 상품에 주문이 몰리면 충돌이 잦을 수 있어, `@Version`과 조건부 UPDATE(`WHERE available_qty >= n`) 중 InventoryService 구현 시 결정한다 (version 칸은 유지).
@Version 컬럼은 애플리케이션 코드에서 직접 수정 금지 (JPA가 수정 시 자동 +1, WHERE version 비교도 자동).

**DB에서 데이터를 직접 고쳐야 할 때:**
- 서버가 켜져 있으면 **항상 `version = version + 1` 함께** 올린다.
  ```sql
  UPDATE orders SET status = 'FAILED', version = version + 1 WHERE id = 1;
  ```
  - 안 올리면 옛 version으로 읽어 둔 작업이 저장할 때 통과해서, 직접 고친 내용을 조용히 덮어씀
  - 다른 칸만 고쳐도 마찬가지 — Hibernate 기본 UPDATE는 모든 칸을 다시 씀 (`@DynamicUpdate` 미사용)
  - 올려서 생기는 손해는 진행 중이던 요청 하나 실패뿐 (의도한 결과)
- 안 올려도 되는 경우: 서버를 내린 점검 시간 / 서버가 다시 건드리지 않는 끝 상태 행(FAILED, CANCELLED 등)
- **version을 낮추는 것은 금지** — 옛 값을 들고 있던 작업이 통과해 락이 무력화됨

---

### 전화번호 AES256, 비밀번호 BCrypt 구분

전화번호: 본인인증/CS 처리 시 복호화가 필요 → 양방향 암호화(AES256).
비밀번호: 복호화 필요 없이 검증만 하면 됨 → 단방향 해시(BCrypt).
용도에 따라 암호화 방식을 구분하는 것이 올바른 설계.

---

### API 로그 두 테이블 분리 (Outbound/Inbound)

나가는 요청(우리 → 외부)과 들어오는 요청(외부 → 우리)은 관심사가 다르다.
분리하면 PG 결제 요청 실패 로그와 배송 콜백 수신 로그를 독립적으로 관리 가능.
트래픽 증가 시 소스별 테이블 추가 분리도 용이.

---

### 외부 연동 Mock 설계 — DIP + 결과 Enum + 필요할 때 하나씩 (A-4, 2026-12-01)

**구조 (DIP):** 인터페이스는 `domain/external/`, 구현체는 `external-mock`.
Service는 인터페이스만 알고, 실제 업체로 바꿀 때 구현체만 교체한다. Service 코드와 테스트는 그대로.

**한 번에 4개가 아니라 Step 직전에 하나씩:**
Gateway 인터페이스는 그걸 부르는 Service가 무엇을 필요로 하는지에 따라 모양이 정해진다.
PG를 미리 `charge(amount)`로 확정하면, 나중에 `PaymentService`를 설계하면서 orderId·결과 객체가 필요해져 고쳐야 한다.
→ 쓰는 쪽(Service)을 설계할 때 같이 정한다. 첫 번째(AuthGateway)에서 공통 규칙만 먼저 정함.

**Mock은 예외 대신 결과 Enum을 돌려준다 (`AuthVerifyResult` 등):**
- 외부 업체가 알려주는 건 "사실"(틀림/만료/횟수 초과)이고, 그걸 사용자에게 어떤 에러로 보여줄지는 우리 비즈니스 판단
- Mock이 BusinessException을 던지면 외부 연동 모듈이 우리 ErrorCode를 알아야 하고, 실제 업체로 바꿀 때 그 판단까지 옮겨야 함
- 결제 실패를 롤백 대신 저장하는 것(위 "결제 실패 처리")과도 맞물림 — 실패를 값으로 받아야 FAILED 저장이 롤백되지 않음

**인증 Mock이 흉내 내는 업체 규칙:** 6자리 난수(SecureRandom), 3분 유효, 5회 틀리면 폐기, 성공 시 소진, 재발송 시 이전 번호 무효.
- 시도 횟수 제한: 6자리는 100만 가지 → 제한이 없으면 3분 안에 대입 공격 가능. 실무 기본이라 Mock에도 넣음
- 동시 요청: `ConcurrentHashMap.compute`로 확인·횟수 증가·소진을 한 번에 처리 (같은 번호로 동시에 맞춰도 한 번만 성공)
- 메모리 보관은 Mock 한정 — 서버 재시작/여러 대 구성이면 사라지거나 공유 안 됨. 직접 구현한다면 Redis(TTL)

**외부 호출 로그 (outbound_api_log):**
- Mock 구현체가 공통 `OutboundApiLogWriter`로 기록, `REQUIRES_NEW` — 본 트랜잭션이 롤백돼도 "외부에 요청했다"는 사실은 남아야 함
- 로그 저장이 실패해도 본 업무는 계속 (로그 때문에 결제가 실패하면 안 됨)
- 민감정보: 전화번호는 `010****5678`로 마스킹, 인증번호는 DB 로그에 남기지 않음 (로그 테이블은 접근 범위가 넓어 유출 경로가 되기 쉬움)
- `api_type`은 Enum(`ExternalApiType`) — 오타로 'PGG' 같은 값이 쌓이는 것 방지, DB 칸은 VARCHAR 그대로

**실패는 입력값으로 재현 (PG부터 적용 예정):** 랜덤 실패는 테스트가 그때그때 달라져 재현이 안 된다. 특정 카드번호/금액이면 특정 실패가 나도록.

---

### BaseEntity / BaseLogEntity 분리

이력성 테이블(OrderHistory, InventoryLog 등)은 append-only 구조.
수정이 없는 테이블에 updated_by 같은 수정자 컬럼이 있으면 불필요하고 의도가 불명확.
BaseLogEntity를 분리해서 append-only 의도를 명확히 표현.

---

### 스타일리스트 계정 — Admin 테이블 분리

**설계:**
Stylist는 Admin 테이블에 STYLIST 역할을 추가하는 방식이 아닌, Stylist 테이블 자체에 email + password를 두어 독립 계정 체계로 관리.

**근거:**
Admin(SUPER_ADMIN/MANAGER)은 시스템 운영자 개념이고, Stylist는 현장 서비스 제공자 개념으로 도메인 성격이 다르다.
Admin 테이블에 STYLIST 역할을 추가하면 Admin과 Stylist가 같은 계정 테이블에 섞여 관리가 복잡해진다.
Stylist 테이블에 계정 정보를 두면 도메인 경계가 명확하고, 프로필 정보(포트폴리오, 전화번호 등)와 계정 정보가 한 곳에 응집된다.

**인증 구조:**
Admin 로그인 구현 패턴을 그대로 재사용. JwtProvider는 공통(common)에 있으므로 bo-api의 Stylist 로그인 엔드포인트만 추가하면 된다.
Security 설정에서 Stylist 접근 가능 엔드포인트(담당 예약 조회, 현장 결제)만 별도 권한으로 제한.

**확장 시:**
실제 PDA 앱을 만들 경우 Stylist 계정 API를 그대로 연동 가능.
