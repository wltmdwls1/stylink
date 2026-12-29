# stylink 비즈니스 로직 구현 계획

## Context

Entity 23종, Enum 13종 완료 상태 (V14 기준, ExternalApiType 포함). Repository 23개 완료, Service/Controller 미구현.
포트폴리오 핵심은 **재고 상태 흐름(AVAILABLE→RESERVED→SOLD, SKU 수량 이동)** + **InventoryLog 추적성** + **주문-결제-재고 오케스트레이터 패턴**.
재고는 SKU(상품+컬러+사이즈 = `product_option`)당 1행 + 상태별 수량 칸(available/reserved/in_transit/unsellable) — A-9, V9.
1차(온라인 쇼핑) 완성 후 2차(O2O 출장) 순서.

---

## 패키지 위치

```
domain/src/main/java/com/stylink/domain/
├── repository/     ← Claude가 JPA Repository 인터페이스 생성 (Phase A)
└── service/        ← 핵심 Service (Phase B~C)

fo-api/src/main/java/com/stylink/fo/
├── controller/     ← Controller
└── dto/            ← Request/Response DTO

domain/src/main/java/com/stylink/domain/external/
└── auth/, pg/, ... ← 외부 연동 인터페이스 + 결과 타입 (DIP)

external-mock/src/main/java/com/stylink/mock/
├── support/        ← Mock 공통 (OutboundApiLogWriter, MaskingUtils)
└── auth/, pg/, ... ← Mock 구현체 (Claude 담당)
```

---

## Phase A — Claude 먼저 준비

### A-1. @Version 적용 대상 (Inventory, Order, StylistSchedule) ✅
- 확인 완료(2026-11-30): 세 Entity 모두 `@Version Long version` + DB `version BIGINT DEFAULT 0`, version setter/builder 없음
- `Inventory`: 동시 주문/예약 시 같은 SKU 초과 판매 방지 — @Version 대신 조건부 UPDATE(`WHERE available_qty >= n`)도 후보, InventoryService 구현 시 결정 (version 칸은 유지)
- `Order`: 결제 API(PENDING→PAID)와 결제대기 만료 배치(PENDING→FAILED)가 같은 주문을 동시에 바꾸는 것 방지 (V4 추가)
- `StylistSchedule`: 같은 일정 중복 예약 방지 (2차)
- 나머지 Entity(Payment 등)에는 추가 안 함 — 한 사용자가 순차 처리하는 흐름이라 동시 변경 경로가 없음
- 면접 대응: "왜 이 세 개만인가?" → 동시에 바꾸는 경로가 실제로 있는 곳에만 적용

### A-2. Repository 인터페이스 일괄 생성 ✅
`domain/repository/` 아래 Entity 23개 → `JpaRepository<Entity, Long>` 23개. **메서드 이름 쿼리(단순 조회)만** 포함.

| 구분 | Repository | 주요 메서드 |
|------|-----------|------------|
| 회원 | `MemberRepository` | `findByEmail`, `findByPhoneHash`, `existsByEmail`, `existsByPhoneHash` |
| | `MemberProfileRepository` | `findByMemberId` |
| | `AdminRepository` | `findByEmail` (BO 로그인) |
| 상품 | `CategoryRepository` | `findByParentId` |
| | `ProductRepository` | `findByCategoryId` |
| | `ProductOptionRepository` | `findByProductId` (상품의 SKU 목록) |
| | `ProductHistoryRepository` | `findByProductIdOrderByIdDesc` |
| 재고 | `InventoryRepository` | `findByOptionId` (SKU당 1행) |
| | `InventoryLogRepository` | `findByInventoryIdOrderByIdDesc`, `findByOrderId`, `findByReservationId` |
| 찜/장바구니 | `WishlistRepository` | `findByMemberId`, `existsByMemberIdAndProductId`, `deleteByMemberIdAndProductId` |
| | `CartRepository` | `findByMemberId` |
| | `CartItemRepository` | `findByCartId`, `findByCartIdAndOptionId` (같은 SKU면 수량만 +) |
| 주문 | `OrderRepository` | `findByOrderNumber`, `findByMemberIdOrderByIdDesc` |
| | `OrderItemRepository` | `findByOrderId` |
| | `OrderHistoryRepository` | `findByOrderIdOrderByIdAsc` |
| | `PaymentRepository` | `findByOrderId` (Optional — order_id UNIQUE) |
| | `DeliveryRepository` | `findByOrderId`, `findByTrackingNumber` |
| 예약 (2차) | `ReservationRepository` | `findByMemberIdOrderByIdDesc`, `findByStylistId` |
| | `ReservationItemRepository` | `findByReservationId` |
| | `StylistRepository` | `findByEmail` (로그인), `findByManagerId` |
| | `StylistScheduleRepository` | `findByStylistIdAndIsBookedFalse` (예약 가능 일정, 필드명 `isBooked`) |
| 연동 로그 | `OutboundApiLogRepository` | `findByOrderId` |
| | `InboundApiLogRepository` | `findByOrderId` |

**해당 Step에서 추가할 `@Query` (사용자가 흐름을 설명해 볼 대상):**
- 재고 조건부 UPDATE (`WHERE available_qty >= :n`) — 동시성 방식 결정과 함께
- fetch join 조회 (주문+주문상품, 예약+예약상품) — N+1 제어
- 배치 대상 조회 — 1차: 결제대기 15분 만료, 배송완료 7일 구매확정 / 2차: 반납 지연
- 상태별 목록(`findByStatus`)은 BO 화면에서 페이징·조건이 붙을 때 추가 (동적 조건이면 QueryDSL 검토)

**같이 고친 것:** `Reservation.stylistScheduleId` 누락 (DB `stylist_schedule_id` NOT NULL인데 Entity에 없었음 — validate는 "DB에만 있는 칸"을 검사하지 않음)

**스캔 누락 발견 → `JpaConfig`로 해결:**
- 앱의 `scanBasePackages("com.stylink")`는 빈 스캔에만 적용, Entity/Repository 스캔은 메인 클래스 패키지(`com.stylink.fo`)만 봄
  → 그동안 Hibernate가 관리하는 Entity 0개, `ddl-auto: validate`도 사실상 아무것도 검사 안 했음
- `domain/config/JpaAuditingConfig` → `JpaConfig`로 이름 변경 + `@EntityScan("com.stylink.domain.entity")` / `@EnableJpaRepositories("com.stylink.domain.repository")`
- 처음으로 실제 validate가 돌자 Enum 칸 오류 발견: Hibernate 6.2+는 MySQL에서 `@Enumerated(STRING)`을 DB ENUM 타입으로 기대
  → Enum 필드 13개에 `@JdbcTypeCode(SqlTypes.VARCHAR)` 추가 (DB는 VARCHAR 유지 — DB ENUM은 값 추가마다 ALTER 필요)
- 검증: 임시 DB에 V1~V12 적용 후 컨텍스트 기동 → Entity 23 / Repository 23 / validate 통과, DB 칸 ↔ Entity 칸 양방향 누락 0

### A-3. InventoryLog 동반 저장 패턴 확립 ✅
재고 상태가 변경될 때마다 InventoryLog를 **반드시** 함께 저장하는 구조.
모든 Service 구현의 기준이 되므로 Phase A에서 패턴을 먼저 정의.

**1) reason이 상태 이동을 가짐** — `InventoryChangeReason(description, from, to)`
- reason마다 상태 이동이 하나로 정해져 있음 (예: `RESERVED_BY_ORDER` = AVAILABLE→RESERVED)
- InventoryLog는 previous/new_status를 reason에서 꺼내 채움 → reason과 상태가 어긋난 로그가 생길 수 없음
- 입고 `STOCKED_BY_ADMIN`은 이전 상태 없음(null → AVAILABLE) — V13에서 `previous_status` NULL 허용

**2) 원인별 정적 팩토리로만 생성** (생성자는 private)
```java
InventoryLog.ofOrder(inventoryId, reason, quantity, orderId)                  // 1차 주문/해제/판매/반품 검수
InventoryLog.ofOrder(inventoryId, reason, quantity, orderId, description)     //   + 반품 불량 사유 등
InventoryLog.ofReservation(inventoryId, reason, quantity, reservationId)      // 2차 예약/취소/출장 시작/반납 검수
InventoryLog.ofReservation(inventoryId, reason, quantity, reservationId, description)
InventoryLog.ofFieldSale(inventoryId, quantity, orderId, reservationId)       // 2차 현장 판매 (IN_TRANSIT→SOLD)
InventoryLog.ofStockIn(inventoryId, quantity, description)                    // 1차 BO 입고
```
- 인자 8개짜리 `of()` 하나 대신 원인별로 나눔 — Long 인자 순서를 바꿔 넣는 실수 방지
- 검증(어기면 `IllegalArgumentException` = 코드 버그): quantity ≥ 1, inventoryId/원인 ID 필수, 팩토리에 맞지 않는 reason 거부 (예: `ofOrder`에 `RESERVED_BY_RESERVATION`)
- 누가 했는지는 공통 created_by(JPA Auditing)가 자동 기록 — 따로 넣지 않음

**3) "재고 변경 = 로그 저장"을 어디서 보장할지는 사용자 결정 (Step 3 InventoryService)**
- 힌트: Inventory 도메인 메서드가 InventoryLog를 돌려주게 하기 / Service의 private 메서드 한 곳으로 모으기

면접 대응: "데이터 정합성이 깨졌을 때 어떻게 추적하나?" → 로그로 전 이력 추적 가능 / "로그가 잘못 쌓이는 건 어떻게 막나?" → reason이 상태 이동을 결정, 팩토리에서 검증

### A-4. external-mock 인터페이스 + 구현체 (DIP 적용)
인터페이스는 `domain` 모듈, 구현체는 `external-mock` 모듈.
나중에 진짜 PG사 API로 교체 시 구현체만 바꾸면 됨 → 의존성 역전 원칙(DIP) 준수.

**진행 방식 (2026-12-01 결정): 한 번에 4개 X → 필요한 Step 직전에 하나씩**
- 이유: 미리 확정하면 Service를 설계하기 전에 인터페이스가 굳음. PG 인터페이스(orderId 전달, 결과 객체 등)는 `PaymentService`를 직접 설계하면서 같이 정하는 게 맞음

| Gateway | 시점 | 상태 |
|---|---|---|
| AuthGateway | Step 1 회원/인증 직전 | ✅ 완료 |
| PgGateway | Step 결제(PaymentService) 직전 | 남음 |
| DeliveryGateway | Step 배송 직전 | 남음 |
| NotificationGateway | 알림 쓰는 첫 Step 직전 | 남음 |

**Mock 공통 규칙 (AuthGateway에서 정함 — 이후 Mock도 따름)**
1. 위치: 인터페이스·결과 타입 `domain/external/{대상}/`, 구현체 `mock/{대상}/Mock{대상}Gateway` (`@Component`, 앱의 `scanBasePackages("com.stylink")`로 등록)
2. 결과: 실패 원인을 Enum 결과 타입으로 돌려줌 (Enum + 한글 설명). 어떤 예외/메시지로 응답할지는 호출하는 Service가 결정 — Mock이 BusinessException을 던지지 않음
3. 결정적 재현: 실패 시나리오는 입력값으로 재현 (랜덤 금지) — 난수는 인증번호처럼 "값 자체"에만
4. 기록: `OutboundApiLogWriter`로 outbound_api_log 기록 — `REQUIRES_NEW`(본 트랜잭션 롤백돼도 호출 사실은 남김), 저장 실패는 삼키고 에러 로그만. 주문 연관 호출은 `OutboundApiLog.ofOrder`, 아니면 `of`
5. 민감정보: 전화번호 마스킹(`MaskingUtils.maskPhone`), 인증번호·카드번호 등은 DB 로그에 남기지 않음
6. 시간: `Clock` 주입 (테스트에서 만료 검증), 테스트는 external-mock 단위 테스트로

**AuthGateway (완료)**
```
// domain/external/auth
AuthGateway.sendCode(phone)                    — 발송, 재요청 시 이전 번호 무효
AuthGateway.verify(phone, code) → AuthVerifyResult
AuthVerifyResult: VERIFIED / MISMATCH / EXPIRED / NOT_REQUESTED / TOO_MANY_ATTEMPTS

// mock/auth/MockAuthGateway
- 6자리 난수(SecureRandom), 3분 유효, 콘솔에 "[MOCK SMS] to=010****5678 인증번호=123456" 출력
- 5회째 틀리면 번호 폐기, 성공하면 번호 소진 (ConcurrentHashMap.compute로 원자적 처리)
- 메모리 보관 → 서버 재시작 시 사라짐 (Mock이라 허용, 직접 구현 시 Redis TTL 후보)
```
- Step 1 `AuthService` 몫: 전화번호 형식 정리(하이픈 제거), 결과별 예외/ErrorCode, VERIFIED 시 회원 상태 UNVERIFIED → VERIFIED, 발송 요청 빈도 제한 여부
- 같이 바뀐 것: `ExternalApiType` Enum 추가(PG/DELIVERY/NOTIFICATION/AUTH), `OutboundApiLog.apiType` String → Enum(DB는 VARCHAR(30) 그대로, Flyway 변경 없음) + 팩토리 `of`/`ofOrder`

**남은 Gateway 메모 (그때 결정)**
- PG: 기존 초안 `charge(amount)`에 orderId·결과 객체 없음, `paymentKey`↔`payment.pg_transaction_id` 이름 통일 필요. 실패는 입력값으로 재현(FAIL_CARD_LIMIT / TIMEOUT 등)
- 배송: 택배사 웹훅 흉내 후보 (bo-api 테스트용 엔드포인트 + inbound_api_log)
- 알림: 수신자가 회원만이 아님(2차 스타일리스트·매니저) → 수신자 종류(MEMBER/STYLIST/ADMIN) + id + 알림 종류 Enum

---

## Phase B — 구현 순서 (1차 온라인)

### Step 공통 검증 흐름 (2026-12-19 B3에서 정함, 2026-12-29 역할 변경)
**기능 하나씩** 이 순서로 한 바퀴 돌고, 사용자가 확인하면 다음 기능으로 간다. (예: Step 1 = 전화번호 인증 → 회원가입 → 로그인+JWT → 내 정보 조회)
사람은 정답(정책·기대값)·결정·이해·수정·머지, Claude는 구현·넓게 찾기·다른 눈, 기계는 편향 없는 확인.

| # | 단계 | 누가 | 막는 사고 |
|---|---|---|---|
| 1 | 정책 예시 표와 기대값 확정 — 경계 포함 여부·기준 시각(서버 수신)·정밀도·시간대·유예 시간까지 숫자로 | 사람 (Claude는 빈칸 찾기만) | AI가 정답을 그럴듯하게 정해 코드·테스트가 같이 틀림 |
| 2 | 중요한 결정(트랜잭션 경계·예외·동시성 방식)을 먼저 고르기 → Claude가 의견 | 사람 → Claude | 답부터 보고 고르는 연습을 못 함 |
| 3 | 테스트 작성 — 정책 표와 아래 7개 질문만 보고, 표 한 줄 = 테스트 하나 | Claude **세션 A** | 코드에 맞춘 테스트 |
| 4 | 테스트 기대값이 정책 표와 같은지 확인 | 사람 | 정책을 잘못 옮김 |
| 5 | 코드 작성 + 이유 설명 (테스트 수정 금지) | Claude **세션 B** | 테스트를 고쳐서 통과 |
| 6 | Stop hook: 테스트 실행 + 테스트 파일 변경 표시 / 핵심 조건을 일부러 망가뜨려 테스트가 잡는지 | 기계 | "다 됐어요" 거짓 완료 / 있으나 마나 한 테스트 |
| 7 | 리뷰 — 규칙 문서 + diff + 작성자 주장은 "검증할 가설"로 넘김 (결론·범위 축소 금지) | Claude **세션 C** | 같은 눈, 결론 넘기기 |
| 8 | (돈·재고·상태·인증 중 위험한 기능만) 다른 회사 무료 모델 검증 | 사람이 옮김 | 같은 모델의 버릇 |
| 9 | 정상 코드 커밋 → **흐름 따라가기** | 사람 | 이해한 것 같은 상태로 넘어감 |
| 10 | **버그 찾기 → 직접 고치기** → 그 버그를 잡는 테스트 추가 | Claude가 심고 사람이 찾음 | 장애 때 원인을 못 좁힘 |
| 11 | PR → CI 테스트 | 기계 (GitHub) | 내 PC에서만 통과, hook 우회 |
| 12 | diff 확인(테스트 파일 변경 표시 포함) → 머지 | 사람 | 되돌리기 어려운 반영 |

#### 어디까지 하나 — 위험도로 나누기
| 등급 | 대상 | 테스트 | 위 단계 |
|---|---|---|---|
| 상 | 돈, 재고, 상태 전이, 인증 | 아래 7개 질문 전부 검토 + 권한 | 전부 |
| 중 | 일반 등록·수정, 조건 있는 조회 | 정상 1개 + 대표 실패 + 권한 | 테스트·코드를 한 세션에서, 기대값 확인은 유지 |
| 하 | DTO, getter, 단순 전달 | 만들지 않음 | 생략 |

**7개 질문** ("상" 기능마다. 해당되면 테스트, 아니면 "해당 없음 + 이유"):
① 같은 요청이 두 번 오면 ② 두 명이 동시에 하면 ③ 경계값 앞·정각·뒤는 ④ 중간에 실패하면 되돌아가나 ⑤ 순서가 틀리면 ⑥ 남의 것을 요청하면 ⑦ 외부 시스템이 늦거나 답이 없으면

- 테스트 종류(모두 JUnit): 계산·규칙은 단위 테스트 / **중복·동시·되돌리기는 실제 MySQL에 연결한 테스트**(가짜 객체엔 UNIQUE·락이 없음) / 권한은 API 테스트(MockMvc). 첫 DB 연결 테스트를 만들 때 CI에도 MySQL 추가.
- 멈추는 기준: 정책 표 모든 줄에 테스트 + 7개 질문에 답 + 핵심 조건을 망가뜨리면 실패. 커버리지 숫자는 참고만.
- 동시성 테스트는 통과해도 증명이 아님 → DB 제약·락을 함께 둔다. 빠진 오류가 나오면 재현 테스트 추가, 새로운 종류면 질문 목록에도 추가.

#### 세션 A → B로 넘길 때
- 세션 A는 컴파일되는 빈 메서드까지만 만든다. 코드가 없어 테스트가 실패하는 게 정상 → Stop hook이 멈춰 세우면 코드를 채우지 말고 "아직 구현 전"이라고 보고.
- 새 테스트 파일은 변경 표시 hook이 못 잡는다(push 안 한 새 파일은 "추가"로 봄). 그래서 4번 확인 뒤 테스트 파일만 `git add` 해 두고, 세션 B가 끝나면 `git diff`에 테스트 파일이 나오는지 본다. 나오면 세션 B가 고친 것.
- 커밋은 테스트가 통과한 뒤 테스트와 코드를 함께.

#### 다른 회사 모델 검증 (8번)
1. Claude가 한 파일로 묶는다: 정책 표, 기능 흐름 전체 코드(`@Transactional`이 있는 Service 포함), 관련 Entity·DDL, 테스트, 질문. 비밀값 제외. "처리했음" 같은 Claude의 결론은 적지 않고, 문제없다고 본 코드도 빼지 않는다.
2. 질문 끝에 항상: "판단하기에 부족한 코드나 정책이 있으면 무엇이 더 필요한지 먼저 말해 줘."
3. 사용자가 새 대화에 붙여 넣고, 답을 줄이지 않고 전부 가져온다.
4. Claude가 지적마다 재현 테스트로 확인해 진짜 버그 / 틀린 지적(이유 함께) / 정책 결정 필요로 나눈다.
- 회사 코드에는 이 방법을 쓰지 않는다.

#### 흐름 따라가기와 버그 찾기 (9·10번)
- 통과 기준: 코드를 안 보고 ① 요청이 지나는 순서 ② 중요한 지점의 값 변화 ③ 여기서 실패하면 어떻게 되는지 말할 수 있다.
- 정상 코드를 커밋한 뒤에만, 따로 만든 실험 브랜치에 심는다(main 머지 금지). Claude는 증상만 말한다.
- 난이도: 오류가 바로 남 → 값만 틀림 → 동시에 요청할 때만 남.
- 도구: 지금은 IntelliJ 디버거 + 로그(요청은 Swagger로 보냄). 브라우저 개발자도구는 Step 2-0 뒤 작은 BO 화면이 생기면.

- AI에게 반복을 맡길 때: 테스트 파일은 고치지 않음, 최대 3번, 같은 실패 2번이면 멈추고 보고, 커밋하지 말고 바뀐 파일 요약을 남김.
- 자세한 이유: `docs/08-study/ai-study/B03-verification-loop.md`

### Step 1: 회원/인증
**왜 먼저?** JWT 로그인 완성 전엔 인증 필요한 API를 Swagger로 테스트 불가

- `MemberService` — 회원가입, 조회, 등급 계산
- `AuthService` — 로그인, JWT 발급, `AuthGateway`(Mock) 전화번호 인증 연동
- `AuthController`, `MemberController` (fo-api)

검증: 회원가입 → 로그인 → JWT 발급 → Authorization 헤더로 인증 API 호출

---

### Step 2-0: BO 상품/재고 등록 (1차, bo-api) — 2026-11-30 추가
**왜 먼저?** 조회(Step 2)할 상품·재고를 넣는 방법이 없었음. 1차/2차 공통 데이터.

- 관리자 로그인 (bo-api) — `AdminRepository.findByEmail`, JWT 발급 (fo-api 회원 로그인과 별도)
  - 첫 관리자 계정 만드는 방법은 이때 결정 (비밀번호 해시를 Flyway 파일에 넣지 않기 — 예: local 프로필 초기화)
- 권한: 상품/재고 등록·수정은 SUPER_ADMIN, MANAGER 둘 다 가능
- 카테고리: Flyway 기초 데이터(V14: 아우터/상의/하의/원피스) — 관리 API 없음
- `ProductService`(BO 쪽)
  - 상품 등록 — 이름/가격/설명/이미지 URL/카테고리 (이미지는 URL 문자열만, S3 업로드는 추후)
  - 옵션(SKU) 추가 — 컬러+사이즈, 추가 시 Inventory 1행(수량 0)도 함께 생성
  - 상품 수정 — **변경 전 값을 ProductHistory에 INSERT 후 Product UPDATE** (이력 추적 포인트)
  - 판매중지/재개 — `ProductStatus` ON_SALE ↔ STOPPED (V13). 이미 들어온 주문·예약은 그대로 진행
- `InventoryService.stockIn()` — 입고: available_qty += n + `InventoryLog.ofStockIn` (null → AVAILABLE)
  - 수량 감소(분실·폐기 등 재고 조정)는 확장 포인트
- `AdminProductController` (bo-api)

검증: 관리자 로그인 → 상품 등록 → 옵션 추가 → 입고 → 가격 수정 시 ProductHistory 1행 → 판매중지 시 fo-api 목록에서 사라짐

---

### Step 2: 상품/재고 조회
**왜 먼저?** 주문 전에 상품을 볼 수 있어야 함. 단순 조회 → 코딩 워밍업.

- `ProductService` — 상품 목록(필터/정렬), 상품 상세, 카테고리 조회 — **ON_SALE만** (판매중지 상품은 404 또는 목록 제외)
- `InventoryService.getStock()` — SKU별 재고 현황 조회만 (available_qty 등, 상태 전환 로직은 Step 3)
- `ProductController` (fo-api) — 상품 상세에 옵션(SKU) 목록 + 구매 가능 수량 표시

---

### Step 3: InventoryService 핵심 ← 포트폴리오 핵심
면접관이 가장 많이 물어볼 부분. 동시성 제어 + InventoryLog 동반 저장이 차별점.

```java
/*
// 기준: SKU(optionId) + 수량 — 재고 1행의 수량 칸 이동
// 동시성: 조건부 UPDATE(WHERE available_qty >= n) vs @Version — 구현 시 결정 (둘 다 면접 포인트)

// AVAILABLE → RESERVED (1차 주문 / 2차 예약)
void reserve(Long optionId, int quantity, Long orderId 또는 reservationId)
  // available_qty < quantity면 BusinessException(INVENTORY_NOT_AVAILABLE)
  // InventoryLog(AVAILABLE→RESERVED, quantity, RESERVED_BY_ORDER / RESERVED_BY_RESERVATION)

// RESERVED → AVAILABLE (주문 취소 / 결제 실패 / 배치 만료 / 예약 취소)
void release(Long optionId, int quantity, InventoryChangeReason reason, ...)
  // 배치의 만료 건 일괄 해제도 이 진입점 사용

// RESERVED → SOLD (1차: 배송 시작 시)
void sell(Long optionId, int quantity, Long orderId)
  // reserved_qty -n, InventoryLog(RESERVED→SOLD, SOLD_BY_ORDER)

// 1차 반품 검수 (BO): SOLD → AVAILABLE(정상) / UNSELLABLE(불량)
//   available_qty +n 또는 unsellable_qty +n
//   reason: RESTORED_BY_RETURN / UNSELLABLE_BY_RETURN
//   2차 반납 확인(IN_TRANSIT→)과 "정상/불량 분기"를 공유 가능 — 나누는 방식은 구현 시 사용자가 결정
*/
```

검증: 같은 SKU 재고 1개에 동시에 reserve 2건 → 1건 성공, 1건 INVENTORY_NOT_AVAILABLE / available_qty가 음수가 되지 않음

---

### Step 4: OrderService (오케스트레이터)
**@Transactional 경계 핵심:** reserve() 실패 시 Order가 DB에 저장되지 않아야 함

```
createOrder():
  1. inventoryService.reserve() 호출 → 실패 시 즉시 예외, Order 미생성
  2. Order(PENDING) + OrderItem 저장
  3. OrderHistory 기록

cancelOrder():
  1. Order 상태 검증 (IN_DELIVERY 이후면 취소 불가 → BusinessException)
  2. inventoryService.release() 호출 (사유: ORDER_CANCELLED)
  3. Order(CANCELLED) + OrderHistory 기록
```

주의: InventoryService에서 REQUIRES_NEW 같은 다른 전파 속성 쓰면 트랜잭션 꼬임 → 기본 REQUIRED 유지

---

### Step 5: PaymentService + MockPgGateway
- `pay(orderId)` — 주문 PENDING 확인 (아니면 거절) → MockPgGateway.charge() → 성공: Order PAID / 실패: Order FAILED + release()
  - PG 성공인데 주문이 이미 FAILED(만료 배치가 먼저 처리) → MockPgGateway.cancel()로 전액 환불 + 안내
- **결제 실패 = 정상 저장 (예외 롤백 아님)** — Payment FAILED + `failCode`/`failMessage` → Order FAILED + OrderHistory → `release()` (reason: `RELEASED_BY_ORDER_FAIL`, description에 fail_code)
  - PG 거절 (도난카드/한도초과/잔액부족/비밀번호 오류) → 바로 FAILED, failCode = PG 에러코드 그대로
  - 전송 실패 (연결 안 됨) → 바로 FAILED, failCode = `PG_CONNECTION_FAILED`
  - 타임아웃 (결과 모름) → **망취소** `MockPgGateway.cancel()` 후 FAILED, failCode = `PG_TIMEOUT`
    - 망취소도 실패 → 관리자 확인용 로그/알림 (PG 거래 조회 배치는 확장 포인트)
  - PG 요청/응답 원문 → `outbound_api_log` (api_type = PG), 별도 트랜잭션(`REQUIRES_NEW`)
- `refund(paymentId)` — MockPgGateway.cancel() 호출
- MockPgGateway 시나리오: 성공 / 거절(사유별 코드) / 전송 실패 / 타임아웃
- 구현 시 사용자가 결정: 실패를 결과값으로 받을지 예외 catch로 받을지, PG 호출을 트랜잭션 안/밖 어디에 둘지, Payment 행을 PG 호출 전(PENDING)에 만들지 후에 만들지

검증: 결제 성공 플로우 / 결제 실패(사유별) → Payment FAILED + fail_code 저장 + Inventory AVAILABLE 복구 / 타임아웃 → 망취소 호출 + FAILED / 실패해도 outbound_api_log 남음 / 만료된 주문 결제 요청 거절 / 결제 중 만료 → 환불

### Step 5-1: batch — 결제대기 만료 (1차 전용)
- 주문 PENDING 15분 초과 **+ `orderType = ONLINE`** → Order FAILED + `release()` (reason: RELEASED_BY_BATCH_EXPIRED)
- 화면 타이머는 10분 (안내용), 서버 기준은 15분 (5분 여유 — 결제 진행 중 만료 방지)
- **결제 vs 배치 동시 처리**: 주문 PENDING→PAID / PENDING→FAILED 중 먼저 바꾼 쪽만 성공해야 함
  - `Order`에 `@Version` 적용 (V4) → 늦게 저장하는 쪽에서 낙관적 락 예외 발생
    - 결제가 늦으면: 예외 잡아서 PG 취소(전액 환불) + 안내
    - 배치가 늦으면: 예외 잡아서 그 주문은 건너뜀 (재고도 건드리지 않음)
  - 주의: 배치를 벌크 UPDATE(JPQL/네이티브)로 하면 @Version 확인 안 됨 → 주문을 하나씩 읽어서 엔티티로 변경
  - 예외 처리, PG 호출을 트랜잭션 안/밖 어디에 둘지는 구현 시 사용자가 결정

검증: 결제 없이 15분 경과 → FAILED + 재고 AVAILABLE / 결제와 배치 동시 실행 → 한쪽만 성공

---

### Step 6: DeliveryService + MockDeliveryGateway
- `startShipping(orderId)` — Order IN_DELIVERY + `inventoryService.sell()` (RESERVED→SOLD)
- `completeDelivery(deliveryId)` — Order DELIVERED + `Delivery.deliveredAt` 기록 (V8, 반품 7일·구매확정 기준)
- 반품 (1차 전용):
  1. 반품 요청: 주문 DELIVERED → RETURN_REQUESTED, 배송 RETURN_REQUESTED — **배송완료 후 7일 이내만** (넘으면 거절)
  2. 택배 회수 도착 (Mock): 배송 RETURNED만 변경 — 주문/재고/환불은 그대로
  3. BO 반품 검수 (센터 직원):
     - 대상: 배송 RETURNED + 주문 RETURN_REQUESTED (검수 대기 상태 따로 없음)
     - 입력: 정상 / 불량 — 2차 반납 확인 API와 같은 입력값으로 맞춤 (Enum 위치는 구현 시 결정)
     - 정상 → 재고 SOLD→AVAILABLE (reason: RESTORED_BY_RETURN) / 불량 → SOLD→UNSELLABLE (reason: UNSELLABLE_BY_RETURN)
     - 공통: 주문 RETURNED + OrderHistory + 환불(`refund()`) — 불량이어도 환불 (고객 과실 판단/반품 거절은 확장 포인트)
  - 반품 지연 알림 없음 (택배사 회수 — 2차 반납 지연 알림과 다름)

### Step 6-1: batch — 구매확정 + 누적 구매금액 (1차 전용)
- 대상: 주문 DELIVERED + `orderType = ONLINE` + `delivery.deliveredAt` 7일 경과 (RETURN_REQUESTED는 자연히 제외)
- 처리: Order PURCHASE_CONFIRMED + OrderHistory → `member.totalPurchaseAmount += 주문 상품 금액` → 100만원 이상이면 VIP
  - 등급은 그 자리에서 재계산, 강등 없음 (구매확정 후엔 반품 불가라 차감할 일 없음)
- **반품 요청 vs batch 동시 처리**: 주문 `@Version`(V4) → 늦은 쪽 낙관적 락 예외 (Step 5-1과 같은 패턴, 벌크 UPDATE 금지)
- **누적액 동시 갱신** (batch vs 2차 현장 결제): `+금액` 원자적 UPDATE 또는 락으로 갱신 손실 방지 — 방식은 구현 시 사용자가 결정
- 고객 안내: 회원 API 응답에 "반영 예정 금액"(구매확정 전 DELIVERED 주문 합계) → 화면에서 "7일 뒤 반영됩니다"
- 확장 포인트: 고객 직접 구매확정, 연간 등급 갱신

검증: 회원가입 → 로그인 → 상품조회 → 주문 → 결제 → 배송시작(SOLD) → 완료 → 7일 후 구매확정 + 누적 반영 (1차 E2E) / 8일째 반품 요청 거절

---

### Step 7: 부가 기능
- `CartService` — 장바구니 담기/삭제/조회
  - 장바구니는 SKU(`cart_item.option_id`) + 수량 — 같은 SKU를 다시 담으면 수량 증가 (UK cart_id + option_id)
  - 추후 결정: 결제 만료(FAILED) 후 장바구니로 돌아왔을 때, 담긴 수량보다 SKU의 available_qty가 부족하면 화면 표시/재주문 처리 방법
- `WishlistService` — 찜 추가/삭제/조회

---

## Phase C — 2차 O2O (1차 완성 후)

1. `InventoryService` 2차 메서드 추가 (1차 `reserve()`/`sell()`은 AVAILABLE/RESERVED 기준이라 현장 재고(IN_TRANSIT)에 못 씀)
   - `transit()` — RESERVED→IN_TRANSIT + InventoryLog (reason: IN_TRANSIT_BY_RESERVATION)
   - 현장 판매용 메서드 — IN_TRANSIT→SOLD + InventoryLog (reason: SOLD_BY_FIELD_SALE) / 이름은 구현 시 결정
   - 현장 결제 실패에 `release()` 쓰지 말 것 (AVAILABLE이 되면 차에 있는 옷이 온라인에서 팔림)
2. `ReservationService`:
   - 예약 생성 전: 출장지 우편번호 검증 (서울만 — 앞 두 자리 01~08, 아니면 예외)
   - 예약 생성 전: 찜 목록 중 고른 옷 개수 ≤ `member.grade.maxStylingItems` (일반 5 / VIP 10), 넘으면 예외
   - 예약 생성 = 즉시 CONFIRMED: StylistSchedule BOOKED + 고른 옵션(SKU)마다 1벌 `reserve()` + `ReservationItem`(option_id, quantity 1) 저장
     - 같은 SKU 중복 선택 불가 (`BusinessPolicy.FIELD_MAX_PER_SKU = 1`, UK reservation_id + option_id) — 같은 옷 추가 구매는 온라인 주문 안내
     - 고객 요청 메모(`requestMemo`) 선택 입력
     - 출장비: VIP + `freeTravelUsed = false` → `travelFee = 0` + `freeTravelUsed = true` / 그 외 → `travelFee = BusinessPolicy.TRAVEL_FEE`(20,000)
     - 동시 무료 예약 2건 → `false → true`가 한 번만 성공하도록 (조건부 UPDATE 또는 락)
   - CONFIRMED → CANCELLED: `ReservationItem`으로 재고 찾아 `release()` (RESERVED→AVAILABLE)
     - 무료 예약이었으면: 고객 취소 + 출장 24시간 전까지 → `freeTravelUsed = false` 복구 / 24시간 이내 → 소진 / MANAGER 취소 → 항상 복구
   - CONFIRMED → IN_PROGRESS: `ReservationItem`으로 재고 찾아 `transit()` + `startedAt` 기록
   - IN_PROGRESS → COMPLETED: `completedAt` 기록 / 재고는 이 시점에 안 바꿈 (판매 건은 결제 성공 때 이미 SOLD, 나머지는 IN_TRANSIT 유지)
3. Stylist 계정 인증 (bo-api):
   - Stylist 로그인 엔드포인트 추가 (Admin 로그인 패턴 재사용)
   - Security 설정: Stylist 접근 가능 엔드포인트 분리 (담당 예약 조회 + 현장 결제)
4. 현장 결제 (bo-api, Stylist 계정으로 호출) — 옛 `StylingSessionService` 역할 (V6에서 `styling_session` 삭제)
   - **출장 끝날 때 1회**: 고른 옷 전부 + 출장비를 FIELD 주문 1건으로 결제 (고객 결제 1번)
   - 현장 주문 생성 — 1차 `createOrder()`와 **별도 메서드** (재고를 새로 잡지 않음)
     - 검증: 예약 IN_PROGRESS + 이 예약의 `ReservationItem`에 있는 옷 + 아직 팔리지도 반납되지도 않은 수량(`quantity - soldQty - returnedQty`) 이내 + 이 예약에 PAID 현장 주문 없음
     - Order(`orderType = FIELD`, `reservationId`, PENDING, 총액 = 옷 합계 + `reservation.travelFee`) + OrderItem + OrderHistory
     - 산 옷 없음 → 출장비만 (OrderItem 없음) / 출장비 0원 + 산 옷 없음 → 주문 안 만듦
   - 결제 → Payment 프로세스 (1차 `pay()` 저장 방식 동일)
     - 성공: Order PAID(끝) + 재고 IN_TRANSIT → SOLD(in_transit_qty -1) + `ReservationItem.soldQty` +1 + 누적 구매금액 반영(옷 금액만, 출장비 제외) + 등급 재계산
     - 실패: Payment/Order FAILED + fail_code 저장, **재고는 IN_TRANSIT 그대로** (`release()` 금지)
     - 다시 결제하려면 현장 주문 새로 생성 (주문 1건 = 결제 1건)
   - 미구매 → 주문 만들지 않음, 상태 변경 없음 (IN_TRANSIT 유지, 반납 확인 대기)
     - 미구매를 결제 실패로 기록하지 말 것 (가짜 주문/결제, 결제 실패 통계 오염)
   - 1차 결제대기 만료 배치는 `orderType = ONLINE`만 조회하도록 (Step 5-1)
   - 현장 판매 반품 불가 — 확장 포인트
5. 반납 확인 (bo-api, 센터 직원이 실물 검수 후 호출):
   - 대상: 예약 COMPLETED + `ReservationItem` 미반납 수량(`quantity - soldQty - returnedQty`) > 0 (출장 중인 예약은 거부)
   - 정상 → IN_TRANSIT→AVAILABLE (in_transit_qty -n, available_qty +n / reason: RESTORED_BY_RETURN_CHECK 반납 정상)
   - 불량 → IN_TRANSIT→UNSELLABLE (in_transit_qty -n, unsellable_qty +n / reason: UNSELLABLE_BY_RETURN_CHECK 반납 불량)
   - 공통: `ReservationItem.returnedQty` +n (CHECK: soldQty + returnedQty ≤ quantity)
   - 스타일리스트 계정으로는 호출 불가 — 옷을 가진 사람이 직접 반납 완료 처리하지 않음 (넘겨주는 사람 ≠ 확인하는 사람)
   - 입력값(정상/불량)은 1차 반품 검수 API와 같게
6. batch: 반납 지연 알림
   - `reservation.completedAt` 후 일정 시간(예: 24시간) 지나도 미반납 수량 > 0인 `ReservationItem` → **해당 스타일리스트 + 담당 매니저**(`stylist.managerId`) 알림(Mock)
   - 상태는 바꾸지 않음 (실물 확인은 사람이 해야 함)
   - 같은 옷이 매일 다시 잡혀 알림이 반복되는 것(중복 알림) 처리는 구현 시 결정
7. 스타일리스트 등록/수정 (bo-api, MANAGER):
   - 담당 매니저 `managerId` 필수 — MANAGER 권한 Admin만 지정 가능 (검증)
   - 매니저 퇴사/팀 이동 시 수정 → 이후 알림은 새 매니저에게
- 확장 포인트 (범위 밖): UNSELLABLE 이후 처리(세탁/수선/폐기), 분실 처리, 현장 판매 반품(예: 결제 후 7일 이내 — 1차 반품 검수 재사용), 미구매 사유 통계, 단계별 알림(24시간 스타일리스트 → 48시간 매니저), 지역 관리, 매니저 소속 변경 이력, 일반회원 직전 취소 수수료, 출장비 미수금 처리, 정책 값(출장비·VIP 기준 등) DB 정책 테이블 + BO 수정

---

## 핵심 참조 파일

- Entity: `domain/src/main/java/com/stylink/domain/entity/`
- Enum: `domain/src/main/java/com/stylink/domain/enums/`
- ErrorCode: `common/src/main/java/com/stylink/common/exception/ErrorCode.java`
- BusinessException: `common/src/main/java/com/stylink/common/exception/BusinessException.java`
- JwtProvider: `common/src/main/java/com/stylink/common/security/JwtProvider.java`
- 설계 문서: `docs/01-state-diagram/`, `docs/02-domain-model/`, `docs/03-erd/`
