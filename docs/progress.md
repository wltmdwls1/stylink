# stylink 진행 상황

> CLAUDE.md에서 옮긴 진행 이력·체크리스트 (2026-12-19 분리 — 규칙이 이력에 묻히지 않게).
> 무엇을 끝냈나를 적는 곳. 왜·주의점은 설계 문서와 커밋 메시지에. 일을 끝내면 여기 체크리스트를 갱신한다.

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
- [x] 검증 흐름 + CI (2026-12-19, B3): Step 공통 검증 흐름(impl-notes2.md Phase B), GitHub Actions `test` + Ruleset(PR 필수·Rebase만·필수 검사), 세션당 PR 1개, 테스트 파일 변경 표시 Stop hook
- [ ] 핵심 비즈니스 로직 구현 (기능 하나씩: 사용자 결정·검증, Claude 구현) ← **다음 할 일**
- [ ] external-mock 구현체 (해당 Step 직전에 하나씩 — AuthGateway ✅, PG/배송/알림 남음)
- [ ] API 명세서 (Swagger 병행)
- [ ] 테스트 시나리오 정의서

### Phase 3 — 선택
- [ ] 시스템 아키텍처 다이어그램
- [ ] 시퀀스 다이어그램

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
