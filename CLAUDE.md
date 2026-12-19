# stylink 프로젝트 컨텍스트

> 이 파일은 PC/태블릿 어디서든 Claude Code가 자동으로 읽는 프로젝트 컨텍스트 파일입니다.

---

## ⚠️ 꼭 지킬 규칙 (어기면 사고 — hook이 못 막는 부분)
- **테스트는 명세다.** 테스트가 실패하면 코드를 고친다. 기대값을 바꾸거나 assert를 약하게 하거나
  테스트를 바꿔치기하면 "틀린 동작이 맞다"고 굳어진다 → 테스트가 틀린 것 같으면 고치지 말고 멈추고
  이유를 설명해 사용자에게 묻는다. (새 테스트 추가, 사용자가 정책 변경을 요청한 경우는 예외)
- **Flyway validate 오류는 알람이다.** `flyway repair`·검증 끄기(`validate-on-migrate: false` 등)·
  `flyway_schema_history` 직접 수정은 알람만 끄고 PC마다 DB가 몰래 달라진다 → 하지 말고 멈추고
  오류 내용을 사용자에게 보고한다.

---

## 사용자 프로필
- Java 백엔드 개발자, 이직 준비 중
- 이 프로젝트는 **이직 포트폴리오용 사이드 프로젝트**

---

## 협업 규칙 (반드시 준수)
- 대화 중 말할 때마다 메모리/구조를 바꾸지 말 것. 대화가 모인 후 확정 시점에 한번에 반영
- 핵심 비즈니스 로직은 **사용자가 직접 구현** (포트폴리오 목적)
- Claude 역할: 방향 제시, 문서 초안, 리팩토링, 테스트 시나리오 제시
- 사용자가 막히면 코드를 바로 주지 말고 방향/힌트 먼저 제시
- 복잡성을 높이는 기능 추가 요청은 신중하게 검토 (핵심 로직이 흐려지지 않도록)
- 상태 확인 질문("최신이니?", "맞니?") → 말로만 설명, 바로 수정/실행 금지
- 작업 요청("만들어줄 수 있니?", "어때?") → 고려사항 + 결과물 미리 보여주기만, 적용 금지
- **"반영해줘" / "업데이트해줘" / "해줘" 명령이 있어야 실제 파일 수정 및 푸시 실행**

---

## Claude 메모리 동기화 (멀티 컴퓨터)
- 메모리 폴더 `~/.claude/projects/C--dev-stylink/memory/` 는 **private 레포 `stylink-claude-memory`** 로 관리
- 사용자가 "메모리 pull" 요청 → 메모리 폴더에서 `git pull`
- 사용자가 "메모리 push" 요청 → 메모리 폴더에서 `git add -A` → commit → `git push`
- 메모리 변경이 있었던 작업이 끝나면 push 필요 여부를 사용자에게 알려줄 것
- 메모리에 비밀번호/토큰/API 키 등 비밀값 **절대 저장 금지** (환경변수로만 관리)

---

## 프로젝트 개요
- 프로젝트명: **stylink** (style + link, 스타일을 연결해준다는 의미)
- GitHub: https://github.com/wltmdwls1/stylink.git
- 로컬(PC): `C:\dev\stylink`
- 핵심 목표: 재고 상태(AVAILABLE/RESERVED/IN_TRANSIT/SOLD/UNSELLABLE) 기반 O2O 커머스 백엔드 — SKU(상품+컬러+사이즈)당 1행 + 상태별 수량 칸

---

## 서비스 범위 (확정)

### 1차 오픈
온라인 쇼핑몰 기본 흐름
```
상품 탐색 → 찜 → 장바구니 → 주문 → 결제(Mock) → 배송(Mock) → 구매확정(배송완료 7일 후 batch)
반품: 배송완료 7일 이내만 → 택배 회수 → BO 반품 검수(정상 AVAILABLE / 불량 UNSELLABLE) → 환불
```

### 2차 오픈
O2O 출장 스타일링 서비스
```
찜 → 스타일링 예약/즉시확정(CONFIRMED) → 출장시작(IN_PROGRESS) → 현장 결제(COMPLETED)
들고 가는 옷: 찜 중 선택, 일반 5벌 / VIP 10벌, 같은 SKU(상품+컬러+사이즈)는 1벌만 — 같은 옷 추가 구매는 온라인 주문 안내
고객 요청 메모: 예약 시 선택 입력 (reservation.request_memo) — 찜은 상품 목록만(수량/메모 없음)
출장비: 20,000원 현장 후불 — 출장 끝날 때 고른 옷 + 출장비 한 번에 결제 (VIP 1회 무료)
재고: AVAILABLE → RESERVED → IN_TRANSIT → SOLD
취소: 출장 시작(IN_PROGRESS) 전만 가능 → RESERVED → AVAILABLE
미구매 재고: 센터 복귀 후 BO 반납 확인(검수) → 정상 AVAILABLE / 불량 UNSELLABLE
반납 확인은 센터 직원(BO)만 — 스타일리스트가 직접 처리하지 않음
반납 지연: batch가 해당 스타일리스트 + 담당 매니저(stylist.manager_id, 고정) 알림만 (자동 상태 변경 없음)
확장 포인트: UNSELLABLE 이후 처리(세탁/수선/폐기), 분실 처리
서비스 지역: 서울만 (센터 서울 1곳 가정, 출장지 우편번호 앞 두 자리 01~08로 판단)
  └ 1차 온라인은 택배라 전국 대상
  └ 확장 포인트: 지역 확대 시 센터 추가 여부, 센터 간 반납 허용 등은 추후 결정
```

### 완전 제외 (재론 금지)
- 쿠폰, 포인트, 리뷰
- 오프라인 매장 방문 스타일링 (프로젝트 완성 후 확장 포인트)

---

## 멀티모듈 구조 (확정)
```
stylink/
├── fo-api         # 고객향 REST API (FO 화면 없음, Swagger로 테스트)
├── bo-api         # 관리자 API (나중에 TypeScript BO 화면 연동)
├── batch          # 스케줄러 (1차: 결제대기 주문 15분 만료, 구매확정(배송완료 7일) / 2차: 반납 지연 알림)
├── domain         # 핵심 비즈니스 로직 + JPA Entity
├── common         # 공통 예외, ApiResponse, 상수, 유틸
└── external-mock  # PG/배송/알림/인증 Mock (인터페이스 기반)
```

### 모듈 의존성
```
fo-api  ──┐
bo-api  ──┼──▶  external-mock  ──▶  domain  ──▶  common
batch   ──┘
```
- fo-api / bo-api / batch는 domain·common에도 직접 의존 (build.gradle 기준)
- 외부 연동은 DIP: 인터페이스는 domain(`domain/external/`), 구현체는 external-mock(`mock/`) — domain은 인터페이스만 알고 Mock 구현체는 모름
- external-mock은 필요한 시점에 하나씩 (Auth 완료 → PG·배송·알림은 해당 Step 직전), 규칙은 `docs/07-impl-notes/impl-notes2.md` A-4

---

## 외부 연동 Mock 목록
| 시스템 | 처리 방식 |
|--------|----------|
| PG (Toss Payments) | 성공/실패/취소 시나리오 시뮬레이션 |
| 배송 | 상태 변경 시뮬레이션 (READY 배송준비 → IN_DELIVERY 배송중 → DELIVERED 배송완료) |
| 알림 | 이벤트 기반 로그 처리 |
| 인증 | 전화번호 기반 Mock (UNVERIFIED → VERIFIED) |

---

## 등급 정책
| 등급 | 기준 | 혜택 |
|------|------|------|
| 일반회원 | 가입 후 기본 | 출장 시 옷 최대 5벌 |
| VIP | 누적 구매 100만원 이상 | 출장 시 옷 최대 10벌 + 출장비 1회 무료 |

- 누적 구매금액: 1차 구매확정 시 / 2차 현장 결제 시 반영 (상품 금액만, 출장비 제외) → 즉시 등급 재계산, 강등 없음
- 출장비 1회 무료: 회원당 1회, 출장 24시간 전 취소·회사 사정 취소면 복구 / 24시간 이내 고객 취소면 소진

---

## 기술 스택
| 영역 | 기술 |
|------|------|
| Backend | Spring Boot (멀티모듈) |
| DB | MySQL |
| Security | Spring Security + JWT |
| File | AWS S3 |
| Logging | Logback + SLF4J |
| Test | JUnit / SpringBootTest |
| API 문서 | Swagger / OpenAPI |
| CI/CD | Jenkins 또는 GitHub Actions (JAR 빌드 수준) |
| BO 화면 | TypeScript (나중에) |

---

## 역할 분담

### Claude가 할 것
- 설계 문서 초안 (상태 다이어그램, ERD, 도메인 모델 등)
- 멀티모듈 프로젝트 초기 셋팅 (build.gradle, 모듈 구조)
- 공통 코드 (ApiResponse, 예외 구조, Auditing 설정)
- JPA Entity 초안 (ERD 기반, 사용자가 검토/수정)
- external-mock 구현체
- 테스트 시나리오 정의 + 엣지케이스/동시성 케이스 제시
- 비즈니스 로직 구현 후 코드리뷰 + 리팩토링 제안

### 사용자가 할 것
- 핵심 비즈니스 로직 전부
  - `InventoryService` (AVAILABLE / RESERVED / IN_TRANSIT / SOLD / UNSELLABLE 흐름, SKU 수량 이동)
  - `OrderService` (주문 생성 → 결제 → 재고 연동, 오케스트레이터 패턴)
  - `ReservationService` (예약 → 예약확정 → 출장 → 현장 판매)
  - `PaymentService` (Mock 호출 + 결과 처리)
- Controller, DTO
- 트랜잭션 경계 결정 (`@Transactional` 위치)
- 예외 처리 전략
- 비즈니스 로직 단위 테스트

---

## 문서 작성 계획

### Phase 1 — 코딩 전 필수 ✅ 완료
- [x] 상태 다이어그램 (재고/주문/예약/회원/결제/배송)
- [x] 도메인 모델 정의서
- [x] ERD (erd.md 테이블 표 + erd-diagram-1st.md / erd-diagram-2nd.md Mermaid 그림)
- [x] JPA Entity 설계서 (실제 코드 기준으로 재생성)
- [x] 인터뷰 Q&A + 설계 결정 근거 (design-decisions.md / interview-qa.md)

### Phase 2 — 구현 (현재 단계)
- [x] 멀티모듈 프로젝트 셋팅 (build.gradle, 모듈 구조, Gradle Wrapper, Application 클래스)
- [x] 공통 코드 (ApiResponse, ErrorCode, BusinessException, BaseEntity, BaseLogEntity, Auditing)
- [x] JPA Entity 구현 (Enum 12종, Entity 23종)
- [x] DB 연결 확인 (MySQL, ${DB_PASSWORD} 환경변수 방식)
- [x] DDL 작성 + 테이블 생성
- [x] GlobalExceptionHandler (common 모듈, BusinessException/@Valid/404/405/500 처리)
- [x] Security 기본 설정 (Spring Security + STATELESS + AuthenticationEntryPoint/AccessDeniedHandler)
- [x] Swagger (springdoc-openapi 2.5.0, fo-api/bo-api 각각)
- [x] JWT 틀 (JwtProvider in common, JwtAuthenticationFilter in fo-api/bo-api)
- [x] Logback 로깅 설정 (logback-spring.xml, 환경별 콘솔/파일 분리)
- [x] 서버 정상 기동 및 동작 확인 완료
- [x] Flyway 도입 (스키마 버전 관리 — `domain/src/main/resources/db/migration/`, V1=초기 DDL, 변경은 새 V 파일로만 / 기존 파일 수정 금지)
- [x] 멀티 PC 개발 환경 구성 (로컬 DB + Flyway 동기화, `docs/setup-guide.md`, Claude 메모리 private 레포)
- [x] Repository 23개 (Spring Data JPA) + JpaConfig 스캔 설정 (@EntityScan / @EnableJpaRepositories)
- [x] 테스트 실행 설정 (useJUnitPlatform + 테스트용 Lombok)
- [ ] 핵심 비즈니스 로직 구현 (사용자 담당) ← **다음 할 일**
- [ ] external-mock 구현체 (해당 Step 직전에 하나씩 — AuthGateway ✅, PG/배송/알림 남음)
- [ ] API 명세서 (Swagger 병행)
- [ ] 테스트 시나리오 정의서

### Phase 3 — 선택
- [ ] 시스템 아키텍처 다이어그램
- [ ] 시퀀스 다이어그램

### 문서 작성 방식
- 마크다운(.md) 파일로 작성 (`docs/` 폴더)
- Claude 초안 → 사용자 검토/수정/확정 → 다음 문서로 이동
- 의존성 순서: 상태 다이어그램 → 도메인 모델 → ERD → Entity

---

## 학습 (docs/08-study)
- 김영한 강의 요약 (완료, 개발 중 참고용) — 저작권 때문에 **비공개 메모리 저장소** `~/.claude/projects/C--dev-stylink/memory/study-summaries/`에 보관 (공개 레포에 올리지 않기)
- `curriculum.md` — 자체 커리큘럼 (설계/AI 활용/인프라/AI 앱). "커리큘럼 이어서 하자" → 이 파일의 진도부터 확인
- `course-analysis.md` — 참고 강의 7개 소개문·그림 분석, 단원별로 다룰 그림·사례

---

## 개발 규칙 (코딩 시 반드시 준수)
- **Enum + 한글 설명** 패턴으로 모든 상태값 관리 (`private final String description`)
- **1차(온라인)** 와 **2차(출장)** 를 코드/주석에서 항상 명확히 구분
- 재고 RESERVE(예약) 시 **동시성 제어** 필수 (중복 예약 / 초과 판매 방지)
- **금액은 BigDecimal + DECIMAL(15,2)** — double/float 금지, 생성은 문자열 또는 `valueOf`
- **금액 비교는 `compareTo`** — equals는 scale까지 비교 (10000 ≠ 10000.00), 테스트는 `isEqualByComparingTo`
- 나눗셈/비율 계산 후 `BusinessPolicy.MONEY_SCALE` / `MONEY_ROUNDING` 적용 (원 단위 확정)
- **기존 코드 수정 작업은 조사 먼저** — 바로 고치지 말고 관련 파일 목록과 현재 구조 요약부터 보여 주고 확인받기 (추측으로 없는 메서드·구조를 지어내는 것 방지)

### 커밋 규칙
- 형식: **"영어 타입: 한글 설명"** (예: `feat: 회원가입 API 추가`) — 목록만 봐도 무엇을 했는지 바로 보이게
- **한 커밋 = 한 가지**, 커밋마다 빌드·테스트 통과 — 문제가 생기면 그 커밋만 되돌릴 수 있게

---

## 규칙이 있는 곳 (필요할 때 읽기)
- 금액·등급·출장비 등 정책 숫자 → `domain/src/main/java/com/stylink/domain/policy/BusinessPolicy.java`
- 설계 이유(왜 이렇게 했나) → `docs/05-interview-qa/design-decisions.md`
- 상태 흐름 → `docs/01-state-diagram/state-diagram.md`
- 도메인 용어·규칙 → `docs/02-domain-model/domain-model.md`

---

## 현재 진행 상태
- [x] 프로젝트 방향 확정
- [x] GitHub 레포 생성 (stylink, public)
- [x] 로컬 클론 완료 (C:\dev\stylink)
- [x] CLAUDE.md 생성 및 GitHub 업로드
- [x] docs 폴더 구조 생성
- [x] 상태 다이어그램 완료 (docs/01-state-diagram/)
- [x] 도메인 모델 정의서 완료 (docs/02-domain-model/)
- [x] ERD 완료 (docs/03-erd/ — erd.md 표 + erd-diagram-1st/2nd.md 그림, erd.xml은 삭제)
- [x] JPA Entity 설계서 완료 (docs/04-entity/)
- [x] 인터뷰 Q&A + 설계 결정 근거 완료 (docs/05-interview-qa/)
- [x] 멀티모듈 프로젝트 셋팅 완료 (6개 모듈, Gradle Wrapper, Application 클래스, application.yml)
- [x] 공통 코드 완료 (ApiResponse, ErrorCode, BusinessException, BaseEntity, BaseLogEntity)
- [x] JPA Entity 완료 (Enum 12종, Entity 23종)
- [x] DB 연결 확인 완료 (MySQL, ${DB_PASSWORD} 환경변수 방식)
- [x] DDL 작성 + 테이블 생성 완료
- [x] 인프라 셋업 완료 (GlobalExceptionHandler / Security / Swagger / JWT / Logback)
- [x] 서버 정상 기동 및 동작 확인 완료
- [x] Flyway 도입 + 멀티 PC 개발 환경 구성 완료 (`docs/setup-guide.md`)
- [x] Repository 23개 + JpaConfig 스캔 설정 + JUnit 5 실행 설정 완료
- [x] A-4 AuthGateway + MockAuthGateway 완료 (external-mock 첫 구현, Mock 공통 규칙 — PG/배송/알림은 해당 Step 직전)
- [ ] 핵심 비즈니스 로직 구현 ← **다음 할 일** (Phase B Step 1 회원/인증부터)
