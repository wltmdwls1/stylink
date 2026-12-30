# 인프라 셋업 노트

> 각 인프라 구성 요소의 목적, 메서드 연결 구조, 핵심 포인트 정리.
> 소스 재분석 시 빠르게 파악하기 위한 레퍼런스.

---

## [인프라] 1. GlobalExceptionHandler

**목적:** 모든 예외 응답을 `ApiResponse.fail(message)` 형태로 통일. Controller까지 예외가 올라오면 여기서 잡아서 일관된 형식으로 내려줌.

**메서드 연결 구조:**
```
throw new BusinessException(ErrorCode.XXX)
    → handleBusinessException()
        → e.getErrorCode().getHttpStatus()   // HTTP 상태 코드 결정
        → e.getMessage()                      // ErrorCode 생성자에서 super(message) 연결됨
        → ApiResponse.fail(message)           // 응답 포장
```

**핵심 포인트:**
- `BusinessException`의 두 생성자 모두 `super(message)`로 연결 → 핸들러는 분기 없이 `e.getMessage()` 하나로 처리
- `NoHandlerFoundException`은 yml 설정 없으면 핸들러에 안 잡힘 (`throw-exception-if-no-handler-found: true` 필수)
- `warn` vs `error` 구분: 예측 가능한 예외(1~4번)는 warn, catch-all(5번)은 error + 스택트레이스
- `common` 모듈에 배치한 이유: `scanBasePackages = {"com.stylink"}` 덕분에 fo-api/bo-api 양쪽에 자동 적용

---

## [인프라] 2. Security 기본 설정

**목적:** JWT 기반 Stateless 인증 구조의 뼈대. 지금은 Swagger 열어두고 나머지 막는 최소 설정. JWT 필터 자리만 예약해둠.

**메서드 연결 구조:**
```
HttpSecurity
    → csrf disable             // REST API는 CSRF 불필요 (쿠키 세션 없음)
    → STATELESS                // 세션 안 씀 → JWT로 대체
    → permitAll: Swagger 경로  // 3단계에서 접속하려면 미리 열어둬야 함
    → anyRequest authenticated // 나머지 전부 차단
    → [JWT 필터 자리]           // 4단계에서 addFilterBefore로 연결
```

**핵심 포인트:**
- `SessionCreationPolicy.STATELESS` 설정 안 하면 Security가 세션 만들려 함 → JWT 인증이 무의미해짐
- Swagger 경로를 여기서 미리 열어야 3단계에서 바로 접속 가능
- JWT 필터는 4단계에서 `addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)`로 연결
- fo-api / bo-api 각각 별도 SecurityConfig → 나중에 권한 정책이 달라질 수 있으므로 분리 유지

---

## [인프라] 3. Swagger

**목적:** Controller/DTO 없이도 API 구조 확인 가능. 비즈니스 로직 구현 시 빠른 테스트 도구.

**메서드 연결 구조:**
```
SwaggerConfig → OpenAPI 빈 등록
    → springdoc이 @RestController 스캔
    → /v3/api-docs 자동 생성
    → /swagger-ui/index.html 에서 렌더링
```

**핵심 포인트:**
- 2단계 SecurityConfig에서 `/swagger-ui/**`, `/v3/api-docs/**` 열어줬기 때문에 접속 가능 (순서 중요)
- fo-api(8080), bo-api(8090) 각각 별도 SwaggerConfig → 서버별 제목/설명 다르게
- springdoc 2.x는 Spring Boot 3.x 전용 (`springdoc-openapi-starter-webmvc-ui`)
- 나중에 JWT 인증 붙으면 SwaggerConfig에 `SecurityScheme` 추가해야 토큰 넣고 테스트 가능
- 접속 URL: fo-api → `http://localhost:8080/swagger-ui/index.html`, bo-api → `http://localhost:8090/swagger-ui/index.html`

---

## [인프라] 4. JWT 틀

**목적:** 로그인 구현 시 바로 붙일 수 있는 토큰 생성/파싱/검증 뼈대. 로그인 로직 자체는 사용자가 직접 구현.

**메서드 연결 구조:**
```
로그인 성공 시 (사용자 구현):
    JwtProvider.generateToken(memberId, role) → JWT 문자열 반환

요청 시:
    JwtAuthenticationFilter.doFilterInternal()
        → extractToken(): Authorization 헤더에서 "Bearer " 제거 → 토큰 추출
        → JwtProvider.validateToken(token): 서명 + 만료 검증
        → JwtProvider.parseToken(token): Claims 반환 (subject=memberId, role)
        → UsernamePasswordAuthenticationToken 생성 → SecurityContextHolder 등록
        → 로그인 구현 시 UserDetailsService 연동으로 교체 예정

SecurityConfig:
    .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
    → 인증 필터 앞에 JWT 필터 삽입 → 토큰 있으면 먼저 SecurityContext 채움
```

**핵심 포인트:**
- `JwtProvider`는 common 모듈에 배치 → fo-api/bo-api 양쪽에서 재사용, DB 조회 없이 순수 토큰 처리만 담당
- `JwtAuthenticationFilter`는 각 API 모듈에 배치 → spring-security 의존성이 API 모듈에 있기 때문
- secret key는 환경변수 `${JWT_SECRET}`으로 관리 → 코드에 하드코딩 금지
- jjwt 0.12.x API: `Jwts.parser().verifyWith().build().parseSignedClaims()` (이전 버전과 다름)
- `validateToken()`에서 `JwtException`을 잡아 false 반환 → 필터에서 토큰 없는 요청처럼 처리됨

---

## [인프라] 5. Logback 로깅 설정

**목적:** 환경별(local/prod) 로그 출력 방식 분리. 운영 환경에서 날짜별 파일로 저장해 오류 추적 가능하게.

**구조:**
```
logback-spring.xml
    → !prod (local/기본): ConsoleAppender → 콘솔 출력 (DEBUG 레벨)
    → prod:               RollingFileAppender → 파일 저장 (INFO 레벨)
        └ logs/fo-api.%d{yyyy-MM-dd}.log, 30일 보관
```

**핵심 포인트:**
- `logback-spring.xml` 파일명이어야 `<springProfile>` 태그 사용 가능 (`logback.xml`은 Spring 프로파일 인식 불가)
- `springProfile name="!prod"` → prod 외 모든 환경(local, 프로파일 없음 포함) 적용
- prod 환경 활성화: `-Dspring.profiles.active=prod` 또는 환경변수 `SPRING_PROFILES_ACTIVE=prod`
- `application.yml`의 `logging.level` 설정은 logback-spring.xml과 함께 동작 (레벨은 yml, 출력 방식은 xml)
- RequestLoggingFilter는 미구현 → 비즈니스 로직 구현 시 서비스 레이어에서 직접 `log.info()`로 남길 것

---

# 구현 전 체크리스트

> 각 도메인 구현 시작 전 반드시 읽고 들어갈 것.
> 설계 단계에서 결정한 내용들 — 구현 시 놓치기 쉬운 포인트 모음.

---

## 1. Entity 상태 전이 메서드 패턴

> 🕐 **적용 시점: 각 도메인 구현 시작 시 (Order/Inventory/Reservation)**

상태를 직접 변경하지 말 것. Entity에 전이 메서드를 두고 규칙을 강제할 것.

```java
// ❌ 금지
// order.setStatus(OrderStatus.PAID);

// ✅ 올바른 방식
// order.pay();
```

각 메서드에서 현재 상태 검증 후 전이. 잘못된 전이 시 BusinessException 던질 것.

**구현 대상:**
- `Order`: pay() / prepare() / ship() / deliver() / cancel() / requestReturn() / returned()
- `Reservation`: confirm() / start() / complete() / cancel()
- `Inventory`: reserve(qty) / release(qty) / transit(qty) / sell(qty) / 반품·반납 검수(정상 → available, 불량 → unsellable) — SKU 수량 칸 이동, 수량 부족 시 예외 (이름·나누는 방식은 구현 시 결정)

---

## 2. order_number 생성 로직

> 🕐 **적용 시점: OrderService 구현 시 (주문 생성 로직)**

형식: `ORD` + 날짜 8자리 + 시퀀스 5자리 = 16자리
예) `ORD2024123100001`

- 날짜는 `LocalDate.now()` 기준
- 시퀀스는 당일 주문 건수 기반 (DB에서 당일 max 조회 후 +1)
- 동시 주문 시 중복 방지 필요 → 유니크 제약으로 최종 방어
- OrderService에서 주문 생성 시 자동 발급

---

## 3. 전화번호 암호화 처리 (AES256 + HMAC-SHA256)

> 🕐 **적용 시점: MemberService 회원가입 구현 시 (Stylist도 동일하게 적용)**

저장 시:
```
전화번호 원문 → AES256(CBC/GCM) 암호화 → phone 저장
전화번호 원문 → HMAC-SHA256 해시       → phone_hash 저장
```

조회/인증 시:
```
입력된 전화번호 → HMAC-SHA256 해시 → phone_hash 로 DB 조회
```

화면 표시 시:
```
phone → AES256 복호화 → 원문 반환
```

- Member, Stylist 둘 다 동일하게 적용
- AES256 키는 환경변수로 관리 (`${AES_SECRET_KEY}`)
- HMAC 키는 AES256 키와 따로 만들어 환경변수로 관리 (이름은 Step 1에서 정함, 이유는 `docs/05-interview-qa/design-decisions.md`)
- 해시하기 전에 하이픈을 빼서 모양을 맞춤 (`010-1234-5678`과 `01012345678`은 해시가 다름)
- 암호화/복호화 유틸 클래스를 common 모듈에 작성

---

## 4. 낙관적 락 예외 처리

> 🕐 **적용 시점: InventoryService.reserve() 구현 시**

Inventory.reserve() 호출 시 동시 요청이 들어오면 `OptimisticLockException` 발생.

```java
/*
try {
    inventory.reserve();
} catch (OptimisticLockException e) {
    throw new BusinessException(ErrorCode.INVENTORY_NOT_AVAILABLE);
}*/
```

- Service 레이어에서 catch 후 사용자 친화적 메시지로 변환
- 재시도 로직은 구현하지 않음 (실패 즉시 응답)

---

## 5. InventoryLog 기록 시점

> 🕐 **적용 시점: InventoryService 구현 시 (상태 변경 메서드마다)**

Inventory 상태 변경 시 반드시 InventoryLog도 함께 기록할 것.

```java
/*
// 1차 주문 예약 — 이전/바뀐 상태(AVAILABLE→RESERVED)는 reason에서 자동으로 채워짐
inventory.reserve(quantity);   // 수량 이동 메서드 이름/방식은 InventoryService 구현 시 결정
inventoryLogRepository.save(
    InventoryLog.ofOrder(inventory.getId(), InventoryChangeReason.RESERVED_BY_ORDER, quantity, order.getId())
);

// 2차 반납 불량 — 불량 사유는 description
InventoryLog.ofReservation(inventory.getId(), InventoryChangeReason.UNSELLABLE_BY_RETURN_CHECK, 1,
    reservation.getId(), "얼룩");
*/
```

- InventoryService 내부에서 상태 변경과 로그 기록을 항상 함께 처리
- 원인 주문/예약은 orderId / reservationId 칸에 남김 (description에 주문번호 넣지 않음) — 팩토리 목록은 impl-notes2 A-3
- description은 불량 사유 등 추가 맥락만

---

## 6. append-only 테이블 주의사항

> 🕐 **적용 시점: 각 해당 도메인 구현 시**

`BaseLogEntity` 사용 테이블은 UPDATE 금지.

- `ProductHistory` — 상품 변경 시 INSERT만 (상품 관리 구현 시)
- `OrderItem` — 주문 생성 시 INSERT만 (OrderService 구현 시)
- `OrderHistory` — 상태 변경 시 INSERT만 (OrderService 구현 시)
- `InventoryLog` — 상태 변경 시 INSERT만 (InventoryService 구현 시)
- `Wishlist` — 찜 추가 시 INSERT만, 삭제는 DELETE (WishlistService 구현 시)

---

## 7. 트랜잭션 경계 (사용자 담당)

> 🕐 **적용 시점: OrderService 구현 시 (@Transactional 위치 결정)**

요청(단계) 하나 안의 변경은 한 트랜잭션으로 묶을 것. 주문 생성과 결제는 요청이 따로라 트랜잭션도 따로다.

- 주문 생성: 재고 RESERVED + Order 생성 + OrderHistory 기록
- 결제 완료: Payment SUCCESS + Order PAID + OrderHistory 기록
- 결제 실패: **롤백 아님** — Payment FAILED(+fail_code/fail_message) + Order FAILED + OrderHistory + 재고 `release()` 를 정상 커밋
  - 롤백하면 주문 생성 때 커밋된 RESERVED는 그대로 남고, 실패 기록도 사라짐
  - 실패를 예외로 던지면 `@Transactional`이 FAILED 저장까지 롤백함 → 실패를 어떻게 전달받을지(결과값/예외 catch)는 구현 시 결정
  - 상세: `docs/05-interview-qa/design-decisions.md` "결제 실패 처리"
- 반품 완료: 재고 AVAILABLE 복구 + 환불 처리 연계

부가 작업(알림)은 트랜잭션 밖에서 처리.
PG 요청/응답 로그(`outbound_api_log`)는 본 트랜잭션이 롤백돼도 남아야 하므로 별도 트랜잭션(`REQUIRES_NEW`)으로 저장.

---

## 8. API 문서화 전환 시점

> 🕐 **적용 시점: 핵심 비즈니스 로직 3개 완성 후**

**현재: Swagger (springdoc-openapi)**
- 구현 중 빠른 API 확인용
- 어노테이션 기반으로 자동 생성

**전환 시점: 아래 3개 완성 후**
- `InventoryService` (재고 상태 전이)
- `OrderService` (주문 생성 → 결제)
- `PaymentService` (Mock 결제 처리)

**전환 후: Testcontainers + data.sql + Spring REST Docs**
- Testcontainers: 실제 MySQL 환경에서 격리된 테스트
- data.sql: 테스트용 최소 더미 데이터 (회원 1명, 상품 1개 등)
- Spring REST Docs: 테스트 코드 기반 API 문서 자동 생성
- 전환 시 Swagger 의존성 제거 + REST Docs 추가만 하면 됨
