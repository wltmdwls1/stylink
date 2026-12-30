# JPA Entity 설계서

> 실제 코드(`domain/src/main/java/com/stylink/domain`) 기준 — Entity / Enum 코드 블록은 소스에서 그대로 옮김
> 테이블 구조는 [ERD](../03-erd/erd.md), 그림은 [1차](../03-erd/erd-diagram-1st.md) / [2차](../03-erd/erd-diagram-2nd.md)
> Lombok(`@Getter`, `@NoArgsConstructor(access = PROTECTED)` 등)과 import는 생략

---

## 설계 원칙

| 항목 | 결정 | 이유 |
|------|------|------|
| 연관관계 | **같은 묶음 안은 객체 참조(B), 밖은 ID 참조(A)** | 아래 기준 참고 — 필요한 곳만 객체로 엮어 N+1·프록시 부담 최소화 |
| 연관관계 방향 | **단방향(자식 → 부모)만** | 부모 쪽 컬렉션(@OneToMany)은 두지 않음 — 필요 시 서비스 구현 때 결정 |
| Fetch 전략 | **ALL LAZY** | N+1은 JPQL fetch join으로 명시적 제어 |
| BaseEntity | **일반/로그 분리** | 일반: 작성자/작성일자/수정자/수정일자, 로그(INSERT 전용): 작성자/작성일자 |
| 상태값 | **Enum + 한글 설명** | `private final String description` 패턴, `@Enumerated(EnumType.STRING)` |
| 낙관적 락(@Version) | **Inventory, Order, StylistSchedule** | 재고 동시 예약 / 결제 vs 만료 배치 / 일정 중복 예약 방지 |

### 연관관계 기준: A(ID 참조) vs B(객체 참조)

질문 하나: **"이게 저것 없이 따로 존재할 수 있나?"**

**B — 객체 참조(`@ManyToOne` / `@OneToOne`)**: 아래 3가지를 모두 만족
1. 생명주기가 붙어 있음 — 부모와 같이 생기고, 부모 없이 의미 없음
2. 거의 항상 같이 씀 — 자식을 볼 때 부모 정보도 대부분 필요
3. 자식 → 부모 방향 (N:1 또는 1:1)

**A — ID 참조(`Long xxxId`)**: 하나라도 해당
- 각자 따로 살아감 (회원은 주문 없이도 존재, 상품은 주문과 무관하게 바뀜)
- 다른 업무 영역 (주문 ↔ 결제/배송, 재고 ↔ 상품 카탈로그, 1차 ↔ 2차)
- 이력/로그 테이블 (쓰기만 함, 원본을 객체로 끌고 올 이유 없음)
- 락이 걸리는 대상 (재고, 일정 — 엮인 객체가 같이 로딩되면 안 됨)

---

## 공통 구조

### BaseEntity (일반 테이블용)

```java
/**
 * 일반 엔티티 공통 필드 (작성자 / 작성일자 / 수정자 / 수정일자)
 * UPDATE가 발생하는 엔티티에 사용
 *
 * 4칸 모두 JPA Auditing이 자동으로 채움 — Service에서 직접 세팅하지 않음
 * 작성자/수정자 값: MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM (각 앱 모듈의 AuditorAware가 결정)
 */
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class BaseEntity {

    @CreatedBy
    @Column(name = "created_by", nullable = false, updatable = false, length = 50)
    private String createdBy;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedBy
    @Column(name = "updated_by", nullable = false, length = 50)
    private String updatedBy;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
```

### BaseLogEntity (이력 테이블용, INSERT 전용)

```java
/**
 * 이력 로그 엔티티 공통 필드 (작성자 / 작성일자만)
 * INSERT만 발생하는 append-only 엔티티에 사용 — 수정이 없으므로 수정자/수정일자 없음
 * (ProductHistory, OrderHistory, InventoryLog 등)
 */
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class BaseLogEntity {

    @CreatedBy
    @Column(name = "created_by", nullable = false, updatable = false, length = 50)
    private String createdBy;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
```

### JpaConfig (Entity/Repository 스캔 + Auditing)

```java
/**
 * JPA 설정 — Entity/Repository 스캔 + Auditing
 *
 * [스캔] 앱의 scanBasePackages("com.stylink")는 빈(@Component/@Configuration) 스캔에만 적용되고,
 * Entity/Repository 스캔은 기본값이 메인 클래스 패키지(com.stylink.fo 등)라 domain 패키지를 못 봄
 * → domain 위치를 여기서 직접 지정 (fo-api/bo-api/batch 모두 이 클래스를 빈 스캔으로 읽음)
 *
 * [Auditing] 작성일자/수정일자 + 작성자/수정자 자동 기록
 * 작성자/수정자는 "지금 누가 요청했나"를 알아야 하는데, 그 정보(Spring Security)는 앱 모듈에만 있음
 * → domain은 Security에 의존하지 않고, 각 앱 모듈이 "auditorProvider" 빈(AuditorAware)을 제공
 *   - fo-api: MEMBER:id
 *   - bo-api: ADMIN:id / STYLIST:id
 *   - batch:  SYSTEM
 *   - 로그인 정보가 없으면(회원가입 등) SYSTEM
 */
@Configuration
@EnableJpaAuditing(auditorAwareRef = "auditorProvider")
@EntityScan("com.stylink.domain.entity")
@EnableJpaRepositories("com.stylink.domain.repository")
public class JpaConfig {
}
```

**작성자/수정자 결정 — 앱 모듈마다 `auditorProvider` 빈(`AuditorConfig`) 제공**

| 모듈 | 값 | 근거 |
|------|----|------|
| fo-api | `MEMBER:{id}` | JwtAuthenticationFilter가 SecurityContext에 넣은 ID |
| bo-api | `ADMIN:{id}` / `STYLIST:{id}` | ROLE_STYLIST면 STYLIST (Stylist 로그인 구현 시 계정 유형 claim으로 교체 — A-2) |
| batch | `SYSTEM` | 배치 처리 |
| 공통 | `SYSTEM` | 로그인 정보 없음 (회원가입 등) |

> domain은 Spring Security에 의존하지 않음 → "지금 누구인가"는 Security가 있는 앱 모듈이 결정

---

## Enum 목록

#### 공통 / 회원

### MemberStatus

```java
public enum MemberStatus {

    ACTIVE("정상"),
    WITHDRAWN("탈퇴");

    private final String description;
}
```

### AuthStatus

```java
public enum AuthStatus {

    UNVERIFIED("인증대기"),
    VERIFIED("인증완료");

    private final String description;
}
```

### MemberGrade

```java
/**
 * 회원 등급
 * 누적 구매금액(구매확정 기준) 100만원 이상 → VIP, 강등 없음 (연간 갱신은 확장 포인트)
 * maxStylingItems — 2차 출장 시 들고 갈 수 있는 옷 최대 개수 (찜 목록 중 선택)
 */
public enum MemberGrade {

    NORMAL("일반회원", 5),
    VIP("VIP", 10);         // 누적 구매 100만원 이상 / 출장비 1회 무료

    private final String description;
    private final int maxStylingItems;
}
```

### AdminRole

```java
public enum AdminRole {

    SUPER_ADMIN("최고관리자"),
    MANAGER("매니저");

    private final String description;
}
```

#### 상품 (1차/2차 공통)

### ProductStatus

```java
/**
 * 상품 판매 상태 (1차/2차 공통)
 * 품절은 상태가 아님 — 옵션(SKU)별 재고 수량(available_qty)으로 판단
 * fo-api 목록/상세/주문/찜/예약은 ON_SALE만 대상, 변경은 bo-api(Admin)만
 */
public enum ProductStatus {

    ON_SALE("판매중"),
    STOPPED("판매중지");   // 노출/주문 중단 — 이미 들어온 주문·예약은 그대로 진행

    private final String description;
}
```

#### 재고 (1차/2차 공통)

### InventoryStatus

```java
/**
 * 재고 상태
 * 1차(온라인): AVAILABLE → RESERVED → SOLD
 *              반품: SOLD → (택배 회수 후 BO 반품 검수) → AVAILABLE(정상) / UNSELLABLE(불량)
 * 2차(출장):   AVAILABLE → RESERVED → IN_TRANSIT → SOLD
 *              미구매: IN_TRANSIT → (센터 복귀 후 BO 반납 확인) → AVAILABLE(정상) / UNSELLABLE(불량)
 */
public enum InventoryStatus {

    AVAILABLE("판매가능"),    // 주문/예약 가능한 정상 재고
    RESERVED("예약됨"),       // 주문 또는 예약으로 선점된 재고 (1차/2차 공통)
    IN_TRANSIT("이동중"),     // 스타일리스트 출장을 위해 이동 중 (2차 전용)
    SOLD("판매완료"),         // 최종 판매 완료
    UNSELLABLE("판매불가");   // 검수 불량 (1차 반품 / 2차 반납 공통) — 이후 처리는 확장 포인트

    private final String description;
}
```

### InventoryChangeReason

```java
/**
 * 재고 상태 변경 이유 (이벤트 타입) — InventoryLog.reason 에서 사용
 * reason마다 상태 이동(from → to)이 하나로 정해져 있음 → InventoryLog는 reason에서 상태를 꺼내 채움
 */
public enum InventoryChangeReason {

    // 입고 (1차 BO) — 밖에서 새로 들어온 수량이라 이전 상태 없음(null)
    STOCKED_BY_ADMIN("관리자 입고", null, AVAILABLE),

    RESERVED_BY_ORDER("주문으로 예약됨", AVAILABLE, RESERVED),                     // 1차
    RESERVED_BY_RESERVATION("출장예약으로 예약됨", AVAILABLE, RESERVED),           // 2차
    RELEASED_BY_ORDER_CANCEL("주문 취소로 해제", RESERVED, AVAILABLE),             // 1차
    RELEASED_BY_ORDER_FAIL("결제 실패로 해제", RESERVED, AVAILABLE),               // 1차
    RELEASED_BY_RESERVATION_CANCEL("예약 취소로 해제", RESERVED, AVAILABLE),       // 2차
    RELEASED_BY_BATCH_EXPIRED("배치 만료로 해제", RESERVED, AVAILABLE),            // 1차 (결제대기 15분)
    IN_TRANSIT_BY_RESERVATION("출장 시작으로 이동", RESERVED, IN_TRANSIT),         // 2차
    SOLD_BY_ORDER("온라인 주문으로 판매완료", RESERVED, SOLD),                     // 1차
    SOLD_BY_FIELD_SALE("현장 판매로 판매완료", IN_TRANSIT, SOLD),                  // 2차
    // 반품/반납 검수 — 설명은 원인만 (결과는 to 상태)
    // 반품 = 고객이 산 걸 돌려줌(1차, SOLD→) / 반납 = 안 산 옷이 센터로 돌아옴(2차, IN_TRANSIT→)
    RESTORED_BY_RETURN("반품 정상", SOLD, AVAILABLE),                  // 1차 — BO 반품 검수 정상
    UNSELLABLE_BY_RETURN("반품 불량", SOLD, UNSELLABLE),               // 1차 — BO 반품 검수 불량
    RESTORED_BY_RETURN_CHECK("반납 정상", IN_TRANSIT, AVAILABLE),      // 2차 — BO 반납 확인 정상
    UNSELLABLE_BY_RETURN_CHECK("반납 불량", IN_TRANSIT, UNSELLABLE);   // 2차 — BO 반납 확인 불량

    private final String description;
    private final InventoryStatus from;   // 이전 상태 (입고만 null)
    private final InventoryStatus to;     // 바뀐 상태
}
```

#### 주문 / 결제 / 배송

### OrderStatus

```java
/**
 * 주문 상태
 * 1차 ONLINE: PENDING → PAID → IN_PREPARATION → IN_DELIVERY → DELIVERED → (7일 경과) PURCHASE_CONFIRMED
 * 2차 FIELD:  PENDING → PAID (끝)
 */
public enum OrderStatus {

    PENDING("결제대기"),             // 주문 생성 완료, 결제 대기 중
    PAID("결제완료"),                // 결제 완료
    IN_PREPARATION("상품준비중"),    // 상품 준비 중
    IN_DELIVERY("배송중"),           // 배송 시작 → 이후 취소 불가
    DELIVERED("배송완료"),           // 배송 완료 → 7일 이내 반품 요청 가능
    PURCHASE_CONFIRMED("구매확정"),  // 1차 전용 — 배송완료 7일 경과(batch) → 반품 불가, 누적 구매금액 반영
    FAILED("결제실패"),              // 결제 실패
    CANCELLED("주문취소"),           // 주문 취소 (IN_DELIVERY 이전만 가능)
    RETURN_REQUESTED("반품요청"),    // 배송완료 후 7일 이내 반품 요청
    RETURNED("반품완료");            // BO 반품 검수 완료 → 재고 AVAILABLE/UNSELLABLE + 환불

    private final String description;
}
```

### OrderType

```java
/**
 * 주문 유형 (V6)
 * ONLINE — 1차 온라인 주문: 결제 → 배송, 결제대기 15분 만료 배치 대상
 * FIELD  — 2차 출장 현장 주문: 출장 끝날 때 현장 결제 1회 (고른 옷 합계 + 출장비), 배송 없음, PAID에서 끝 (반품 불가 — 확장 포인트)
 *          예약 1건당 PAID 현장 주문 최대 1건 / 산 옷이 없으면 출장비만 (출장비 0원이면 주문 안 만듦)
 * OFFLINE이라 부르지 않는 이유: "오프라인 매장 방문"은 범위 제외 항목이라 혼동 방지
 */
public enum OrderType {

    ONLINE("온라인"),
    FIELD("현장");

    private final String description;
}
```

### PaymentStatus

```java
/**
 * 결제 상태 (Mock 기반)
 * 배송 시작(IN_DELIVERY) 전 → 취소(CANCEL) 처리
 * 배송 시작(IN_DELIVERY) 후 → 환불(REFUND) 처리
 */
public enum PaymentStatus {

    PENDING("결제대기"),              // 결제 요청 중
    SUCCESS("결제완료"),              // 결제 승인 완료
    FAILED("결제실패"),               // 결제 실패 → 주문 FAILED + 재고 RESERVED 해제
    CANCEL_REQUESTED("취소요청"),    // 취소 요청 중 (배송 시작(IN_DELIVERY) 전)
    CANCELLED("취소완료"),            // 결제 취소 완료
    REFUND_REQUESTED("환불요청"),    // 환불 요청 중 (배송 시작(IN_DELIVERY) 후 반품)
    REFUNDED("환불완료");             // 환불 완료

    private final String description;
}
```

### DeliveryStatus

```java
/**
 * 배송 상태 (Mock 기반, 1차 온라인 전용)
 * READY → IN_DELIVERY → DELIVERED
 */
public enum DeliveryStatus {

    READY("배송준비"),              // 배송 준비 중
    IN_DELIVERY("배송중"),          // 배송 시작
    DELIVERED("배송완료"),          // 배송 완료
    RETURN_REQUESTED("반품요청"),   // 반품 요청
    RETURNED("반품완료");           // 반품 완료 → Order RETURNED + 재고 AVAILABLE 복구 + 환불 처리 연계

    private final String description;
}
```

#### 2차 (출장)

### ReservationStatus

```java
/**
 * 예약 상태 (2차 O2O 출장 스타일링)
 * CONFIRMED → IN_PROGRESS → COMPLETED
 * 고객이 가능 일정 선택 시 즉시 자동 확정 (PENDING 없음)
 */
public enum ReservationStatus {

    CONFIRMED("예약확정"),    // 고객이 가능 일정 선택 시 즉시 자동 확정 — StylistSchedule BOOKED + 재고 RESERVED
    IN_PROGRESS("진행중"),    // 스타일리스트 출장 시작 → 재고 IN_TRANSIT 처리, 이후 취소 불가
    COMPLETED("완료"),        // 현장 스타일링 종료 (reservation.completed_at 기록) — 구매 옷은 현장 주문으로 SOLD, 미구매 옷은 IN_TRANSIT 유지 → 센터 반납 검수
    CANCELLED("취소");        // 예약 취소 (IN_PROGRESS 이전만 가능)

    private final String description;
}
```

---

## Entity 상세 — 회원 / 관리자

### Member

```java
@Entity
@Table(name = "member")
public class Member extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "email", nullable = false, unique = true, length = 100)
    private String email;

    // BCrypt 암호화 (단방향)
    @Column(name = "password", nullable = false, length = 255)
    private String password;

    // AES256(CBC/GCM) 암호화 — 복호화 가능, 화면 표시용
    @Column(name = "phone", nullable = false, length = 255)
    private String phone;

    // HMAC-SHA256 해시 — 단방향, 중복체크/검색/인증용
    @Column(name = "phone_hash", nullable = false, unique = true, length = 64)
    private String phoneHash;

    @Column(name = "name", nullable = false, length = 50)
    private String name;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private MemberStatus status;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "auth_status", nullable = false, length = 20)
    private AuthStatus authStatus;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "grade", nullable = false, length = 20)
    private MemberGrade grade;

    // 누적 구매 금액 (VIP 등급 판단 기준)
    @Column(name = "total_purchase_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal totalPurchaseAmount;

    // VIP 출장비 1회 무료 사용 여부 (V8) — 24시간 전 고객 취소 / 회사 사정 취소 시에만 false로 복구
    @Column(name = "free_travel_used", nullable = false)
    private boolean freeTravelUsed = false;
}
```

### MemberProfile

```java
@Entity
@Table(name = "member_profile")
public class MemberProfile extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 객체 참조 (B) — 회원가입 때 같이 생성되는 회원의 일부 (1:1, 단방향)
    // FK가 member_profile 쪽에 있으므로 LAZY 정상 동작
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false, unique = true)
    private Member member;

    @Column(name = "height")
    private Integer height;

    @Column(name = "weight")
    private Integer weight;

    // 상의 사이즈 (S, M, L, XL 등)
    @Column(name = "top_size", length = 10)
    private String topSize;

    // 하의 사이즈 (28, 30 등)
    @Column(name = "bottom_size", length = 10)
    private String bottomSize;
}
```

### Admin

```java
@Entity
@Table(name = "admin")
public class Admin extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "email", nullable = false, unique = true, length = 100)
    private String email;

    // BCrypt 암호화 (단방향)
    @Column(name = "password", nullable = false, length = 255)
    private String password;

    @Column(name = "name", nullable = false, length = 50)
    private String name;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "role", nullable = false, length = 20)
    private AdminRole role;
}
```

---

## Entity 상세 — 상품 / 재고 (1차/2차 공통)

### Category

```java
@Entity
@Table(name = "category")
public class Category extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "name", nullable = false, length = 50)
    private String name;

    // 셀프 참조 (부모 카테고리) - nullable: 최상위 카테고리는 null
    @Column(name = "parent_id")
    private Long parentId;
}
```

### Product

```java
@Entity
@Table(name = "product")
public class Product extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "category_id", nullable = false)
    private Long categoryId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "price", nullable = false, precision = 15, scale = 2)
    private BigDecimal price;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    // 이미지 URL 문자열만 저장 — S3 업로드는 추후 별도 작업
    @Column(name = "image_url", length = 500)
    private String imageUrl;

    // 판매 상태 (V13) — fo-api는 ON_SALE만 노출/주문, 품절은 재고 수량으로 판단
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private ProductStatus status = ProductStatus.ON_SALE;
}
```

### ProductHistory

```java
/**
 * 상품 변경 이력 (append-only)
 * 상품 정보 변경 시 새 레코드 INSERT
 * OrderItem이 주문 시점의 상품 정보를 참조할 때 사용
 */
@Entity
@Table(name = "product_history")
public class ProductHistory extends BaseLogEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "price", nullable = false, precision = 15, scale = 2)
    private BigDecimal price;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "image_url", length = 500)
    private String imageUrl;
}
```

### ProductOption

```java
/**
 * 상품 옵션 (SKU) — 손님이 실제로 고르는 단위 (상품 + 컬러 + 사이즈)
 * 예: 베이직 티셔츠 / 블랙 / M
 *
 * 재고(Inventory)는 옵션당 1행
 * 가격은 Product에 있음 (옵션별 가격 차이는 확장 포인트)
 */
@Entity
@Table(name = "product_option",
        uniqueConstraints = @UniqueConstraint(columnNames = {"product_id", "color", "size"}))
public class ProductOption extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 객체 참조 (B) — 상품과 같이 등록되는 상품의 일부, 옵션 표시 시 상품명이 항상 필요
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(name = "color", nullable = false, length = 30)
    private String color;

    @Column(name = "size", nullable = false, length = 10)
    private String size;
}
```

### Inventory

```java
/**
 * 재고 (⭐ 핵심 엔티티) — SKU(ProductOption)당 1행, 상태별 수량 칸
 *
 * 상태 이동 = 수량을 칸에서 칸으로 옮김 (한 행 UPDATE)
 * 1차(온라인): available → reserved → (배송 시작 시 SOLD, 칸에서 빠짐)
 *              결제 실패/만료: reserved → available
 *              반품 검수: (SOLD) → available(정상) / unsellable(불량)
 * 2차(출장):   available → reserved → in_transit → (현장 결제 시 SOLD, 칸에서 빠짐)
 *              예약 취소: reserved → available
 *              반납 확인: in_transit → available(정상) / unsellable(불량)
 *
 * SOLD(판매완료)는 칸 없음 — 판매 수량은 주문(OrderItem)에서 계산
 * 동시성 제어 방식(조건부 UPDATE vs @Version)은 InventoryService 구현 시 결정
 */
@Entity
@Table(name = "inventory")
public class Inventory extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "option_id", nullable = false, unique = true)
    private Long optionId;

    // AVAILABLE(판매가능)
    @Column(name = "available_qty", nullable = false)
    private int availableQty;

    // RESERVED(예약됨) — 1차 주문 / 2차 예약 공통
    @Column(name = "reserved_qty", nullable = false)
    private int reservedQty;

    // IN_TRANSIT(이동중) — 2차 전용
    @Column(name = "in_transit_qty", nullable = false)
    private int inTransitQty;

    // UNSELLABLE(판매불가) — 1차 반품 불량 / 2차 반납 불량
    @Column(name = "unsellable_qty", nullable = false)
    private int unsellableQty;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
```

### InventoryLog

```java
/**
 * 재고 수량 이동 이력 (append-only) — "몇 개가 어디서 어디로, 무엇 때문에"
 * 한 벌씩 추적하지 않으므로 원인 주문/예약을 함께 남김 (입고는 원인 없음 → 둘 다 null)
 *
 * 생성은 원인별 정적 팩토리로만 — 이전/바뀐 상태는 reason에서 꺼내 채움 (어긋난 로그 방지)
 *   - 1차 주문/반품:      ofOrder
 *   - 2차 예약/출장/반납: ofReservation
 *   - 2차 현장 판매:      ofFieldSale (주문 + 예약 둘 다)
 *   - 1차 BO 입고:        ofStockIn
 * 누가 했는지는 created_by(JPA Auditing)가 자동 기록
 */
@Entity
@Table(name = "inventory_log")
public class InventoryLog extends BaseLogEntity {

    // 주문이 원인인 reason (1차)
    private static final Set<InventoryChangeReason> ORDER_REASONS = EnumSet.of(
            RESERVED_BY_ORDER, RELEASED_BY_ORDER_CANCEL, RELEASED_BY_ORDER_FAIL, RELEASED_BY_BATCH_EXPIRED,
            SOLD_BY_ORDER, RESTORED_BY_RETURN, UNSELLABLE_BY_RETURN);

    // 예약이 원인인 reason (2차)
    private static final Set<InventoryChangeReason> RESERVATION_REASONS = EnumSet.of(
            RESERVED_BY_RESERVATION, RELEASED_BY_RESERVATION_CANCEL, IN_TRANSIT_BY_RESERVATION,
            RESTORED_BY_RETURN_CHECK, UNSELLABLE_BY_RETURN_CHECK);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "inventory_id", nullable = false)
    private Long inventoryId;

    // 입고(STOCKED_BY_ADMIN)일 때만 null (V13)
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "previous_status", length = 20)
    private InventoryStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "new_status", nullable = false, length = 20)
    private InventoryStatus newStatus;

    // 옮겨진 수량 (항상 양수)
    @Column(name = "quantity", nullable = false)
    private int quantity;

    // 이벤트 타입 Enum (필수)
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "reason", nullable = false, length = 30)
    private InventoryChangeReason reason;

    // 원인 주문 (1차 주문 / 2차 현장 주문)
    @Column(name = "order_id")
    private Long orderId;

    // 원인 예약 (2차)
    @Column(name = "reservation_id")
    private Long reservationId;

    // 추가 맥락 (자유텍스트, 불량 사유 등)
    @Column(name = "description", length = 255)
    private String description;

    private InventoryLog(Long inventoryId, InventoryChangeReason reason, int quantity,
                         Long orderId, Long reservationId, String description) {
        if (inventoryId == null) {
            throw new IllegalArgumentException("inventoryId는 필수입니다.");
        }
        if (quantity <= 0) {
            throw new IllegalArgumentException("재고 이동 수량은 1 이상이어야 합니다. quantity=" + quantity);
        }
        this.inventoryId = inventoryId;
        this.reason = reason;
        this.previousStatus = reason.getFrom();
        this.newStatus = reason.getTo();
        this.quantity = quantity;
        this.orderId = orderId;
        this.reservationId = reservationId;
        this.description = description;
    }

    /** 1차 주문이 원인 — 예약/해제/판매완료/반품 검수 */
    public static InventoryLog ofOrder(Long inventoryId, InventoryChangeReason reason, int quantity, Long orderId) {
        return ofOrder(inventoryId, reason, quantity, orderId, null);
    }

    /** 1차 주문이 원인 + 추가 맥락 (예: 반품 불량 사유) */
    public static InventoryLog ofOrder(Long inventoryId, InventoryChangeReason reason, int quantity,
                                       Long orderId, String description) {
        requireReason(reason, ORDER_REASONS);
        requireId(orderId, "orderId");
        return new InventoryLog(inventoryId, reason, quantity, orderId, null, description);
    }

    /** 2차 예약이 원인 — 예약/취소 해제/출장 시작/반납 검수 */
    public static InventoryLog ofReservation(Long inventoryId, InventoryChangeReason reason, int quantity,
                                             Long reservationId) {
        return ofReservation(inventoryId, reason, quantity, reservationId, null);
    }

    /** 2차 예약이 원인 + 추가 맥락 (예: 반납 불량 사유) */
    public static InventoryLog ofReservation(Long inventoryId, InventoryChangeReason reason, int quantity,
                                             Long reservationId, String description) {
        requireReason(reason, RESERVATION_REASONS);
        requireId(reservationId, "reservationId");
        return new InventoryLog(inventoryId, reason, quantity, null, reservationId, description);
    }

    /** 2차 현장 판매 — 현장 주문 + 원래 예약 둘 다 남김 (IN_TRANSIT → SOLD) */
    public static InventoryLog ofFieldSale(Long inventoryId, int quantity, Long orderId, Long reservationId) {
        requireId(orderId, "orderId");
        requireId(reservationId, "reservationId");
        return new InventoryLog(inventoryId, SOLD_BY_FIELD_SALE, quantity, orderId, reservationId, null);
    }

    /** 1차 BO 입고 — 원인 주문/예약 없음 (null → AVAILABLE) */
    public static InventoryLog ofStockIn(Long inventoryId, int quantity, String description) {
        return new InventoryLog(inventoryId, STOCKED_BY_ADMIN, quantity, null, null, description);
    }

    private static void requireReason(InventoryChangeReason reason, Set<InventoryChangeReason> allowed) {
        if (reason == null || !allowed.contains(reason)) {
            throw new IllegalArgumentException("이 팩토리에서 쓸 수 없는 reason입니다. reason=" + reason);
        }
    }

    private static void requireId(Long id, String name) {
        if (id == null) {
            throw new IllegalArgumentException(name + "는 필수입니다.");
        }
    }
}
```

---

## Entity 상세 — 1차 (온라인): 찜 / 장바구니 / 주문 / 결제 / 배송

> Order / OrderItem / OrderHistory / Payment는 2차 현장 주문(FIELD)에서도 사용

### Wishlist

```java
@Entity
@Table(name = "wishlist",
        uniqueConstraints = @UniqueConstraint(columnNames = {"member_id", "product_id"}))
public class Wishlist extends BaseLogEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "product_id", nullable = false)
    private Long productId;
}
```

### Cart

```java
@Entity
@Table(name = "cart")
public class Cart extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 회원 1명에 장바구니 1개
    @Column(name = "member_id", nullable = false, unique = true)
    private Long memberId;
}
```

### CartItem

```java
/**
 * 장바구니 상품 (1차 온라인)
 * SKU(ProductOption) 단위로 담김 — 같은 SKU를 또 담으면 행 추가 대신 quantity 증가
 */
@Entity
@Table(name = "cart_item",
        uniqueConstraints = @UniqueConstraint(columnNames = {"cart_id", "option_id"}))
public class CartItem extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 객체 참조 (B) — 장바구니의 일부
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cart_id", nullable = false)
    private Cart cart;

    // ID 참조 (A) — 상품 카탈로그는 다른 영역
    @Column(name = "option_id", nullable = false)
    private Long optionId;

    @Column(name = "quantity", nullable = false)
    private int quantity;
}
```

### Order

```java
/**
 * 주문 — 1차 온라인(ONLINE) + 2차 출장 현장(FIELD) 공용
 * 테이블명: orders (order는 SQL 예약어)
 * FIELD 주문: 배송 없음, PENDING → PAID(끝) / FAILED, 반품 불가(확장 포인트)
 */
@Entity
@Table(name = "orders")
public class Order extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 고객 노출용 주문번호 (ORD+날짜8자리+시퀀스5자리)
    @Column(name = "order_number", nullable = false, unique = true, length = 16)
    private String orderNumber;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    // 주문 유형 (V6) — 결제대기 만료 배치는 ONLINE만 대상
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "order_type", nullable = false, length = 20)
    private OrderType orderType;

    // [2차] 현장 주문일 때만 — 어느 출장 예약에서 나온 주문인지 (ONLINE은 null)
    @Column(name = "reservation_id")
    private Long reservationId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 30)
    private OrderStatus status;

    @Column(name = "total_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal totalAmount;

    // 낙관적 락 — 결제(PENDING→PAID)와 만료 배치(PENDING→FAILED)가 동시에 바꾸면 늦은 쪽 실패
    // 주의: 벌크 UPDATE(JPQL/네이티브)는 @Version을 확인하지 않음 → 배치는 엔티티 단위로 변경
    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
```

### OrderItem

```java
/**
 * 주문 상품 (append-only — 생성 후 변경 없음, 1차 ONLINE / 2차 FIELD 공통)
 * 주문 시점의 상품명·옵션·단가를 스냅샷으로 저장
 */
@Entity
@Table(name = "order_item")
public class OrderItem extends BaseLogEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 객체 참조 (B) — 주문과 같이 생성, 주문 없이 의미 없음, 주문 상세에서 항상 같이 조회
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    // ID 참조 (A) — 상품 카탈로그는 다른 영역
    @Column(name = "option_id", nullable = false)
    private Long optionId;

    // 주문 시점 상품명 스냅샷
    @Column(name = "name", nullable = false, length = 100)
    private String name;

    // 주문 시점 옵션 스냅샷 (예: 블랙 / M)
    @Column(name = "option_name", nullable = false, length = 50)
    private String optionName;

    // 주문 시점 단가 스냅샷
    @Column(name = "price", nullable = false, precision = 15, scale = 2)
    private BigDecimal price;

    @Column(name = "quantity", nullable = false)
    private int quantity;
}
```

### OrderHistory

```java
/**
 * 주문 상태 변경 이력 (append-only)
 */
@Entity
@Table(name = "order_history")
public class OrderHistory extends BaseLogEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 30)
    private OrderStatus status;
}
```

### Payment

```java
/**
 * 결제 (Mock 기반)
 * 배송 시작(IN_DELIVERY) 전 → 취소(CANCELLED)
 * 배송 시작(IN_DELIVERY) 후 → 환불(REFUNDED)
 */
@Entity
@Table(name = "payment")
public class Payment extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false, unique = true)
    private Long orderId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 30)
    private PaymentStatus status;

    @Column(name = "amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    // PG사 거래 ID (Mock)
    @Column(name = "pg_transaction_id", length = 100)
    private String pgTransactionId;

    // [1차] 결제 실패 사유 — FAILED일 때만 값 있음 (V5)
    // PG 거절: PG 에러코드 그대로 / PG 응답 없음: 우리 코드 (PG_CONNECTION_FAILED, PG_TIMEOUT)
    // PG 요청/응답 원문은 outbound_api_log에 별도 저장
    @Column(name = "fail_code", length = 50)
    private String failCode;

    @Column(name = "fail_message", length = 255)
    private String failMessage;
}
```

### Delivery

```java
/**
 * 배송 (Mock 기반, 1차 온라인 전용)
 * RETURNED 시 → Order 상태 변경 + 재고 복구 + 환불 처리 연계
 */
@Entity
@Table(name = "delivery")
public class Delivery extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false, unique = true)
    private Long orderId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 30)
    private DeliveryStatus status;

    @Column(name = "zip_code", nullable = false, length = 10)
    private String zipCode;

    @Column(name = "address", nullable = false, length = 255)
    private String address;

    @Column(name = "address_detail", length = 100)
    private String addressDetail;

    // 운송장 번호 (Mock)
    @Column(name = "tracking_number", length = 100)
    private String trackingNumber;

    // 배송완료 시각 (V8) — DELIVERED 전환 시 기록 / 반품 가능 7일·구매확정 batch 기준 (1차)
    @Column(name = "delivered_at")
    private LocalDateTime deliveredAt;
}
```

---

## Entity 상세 — 2차 (O2O 출장)

### Stylist

```java
@Entity
@Table(name = "stylist")
public class Stylist extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 담당 매니저 (admin.id, MANAGER 권한만) — 스타일리스트마다 고정, 반납 지연 알림 대상 (2차, V7)
    @Column(name = "manager_id", nullable = false)
    private Long managerId;

    @Column(name = "name", nullable = false, length = 50)
    private String name;

    @Column(name = "email", nullable = false, unique = true, length = 100)
    private String email;

    // BCrypt 단방향 해시 — bo-api 로그인용 (Admin과 별도 계정 체계)
    @Column(name = "password", nullable = false, length = 255)
    private String password;

    // AES256(CBC/GCM) 암호화 — 복호화 가능, 화면 표시용
    @Column(name = "phone", nullable = false, length = 255)
    private String phone;

    // HMAC-SHA256 해시 — 단방향, 중복체크/검색/인증용
    @Column(name = "phone_hash", nullable = false, unique = true, length = 64)
    private String phoneHash;

    @Column(name = "profile_image_url", length = 500)
    private String profileImageUrl;
}
```

### StylistSchedule

```java
/**
 * 스타일리스트 가능 일정 (2차 O2O 출장 스타일링)
 * 예약 확정 시 is_booked = true (동시성 제어 필수 — 중복 예약 방지)
 * 예약 취소 시 is_booked = false 복구
 */
@Entity
@Table(name = "stylist_schedule")
public class StylistSchedule extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "stylist_id", nullable = false)
    private Long stylistId;

    @Column(name = "available_at", nullable = false)
    private LocalDateTime availableAt;

    @Column(name = "is_booked", nullable = false)
    private boolean isBooked = false;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;
}
```

### Reservation

```java
/**
 * 예약 (2차 O2O 출장 스타일링)
 * 고객이 가능 일정 선택 시 즉시 CONFIRMED — StylistSchedule BOOKED + 재고 RESERVED
 * IN_PROGRESS 시점: 재고 IN_TRANSIT (이후 취소 불가)
 */
@Entity
@Table(name = "reservation")
public class Reservation extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "member_id", nullable = false)
    private Long memberId;

    @Column(name = "stylist_id", nullable = false)
    private Long stylistId;

    // 예약한 스타일리스트 일정 (묶음 밖 → ID 참조)
    @Column(name = "stylist_schedule_id", nullable = false)
    private Long stylistScheduleId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "status", nullable = false, length = 20)
    private ReservationStatus status;

    // 출장 예정 일시 (CONFIRMED 시점에 확정)
    @Column(name = "scheduled_at")
    private LocalDateTime scheduledAt;

    // 출장지 우편번호 — 서비스 지역 판단 (현재 서울 한정: 앞 두 자리 01~08)
    @Column(name = "zip_code", nullable = false, length = 10)
    private String zipCode;

    // 출장 주소
    @Column(name = "address", length = 255)
    private String address;

    // 고객 요청 메모 (V11) — 예약할 때 스타일리스트에게 남기는 요청 사항, 선택 입력
    @Column(name = "request_memo", length = 500)
    private String requestMemo;

    // 출장비 (V8) — 예약 시점 금액 저장 (일반 20,000 / VIP 1회 무료면 0), 현장 결제 때 옷값과 합산 / 누적 구매금액 제외
    @Column(name = "travel_fee", nullable = false, precision = 15, scale = 2)
    private BigDecimal travelFee;

    // 출장 시작 시각 — IN_PROGRESS 전환 시 기록 (V6, styling_session에서 이동)
    @Column(name = "started_at")
    private LocalDateTime startedAt;

    // 현장 완료 시각 — COMPLETED 전환 시 기록 (V6) / 반납 지연 알림 배치의 "완료 후 24시간" 기준
    @Column(name = "completed_at")
    private LocalDateTime completedAt;
}
```

### ReservationItem

```java
/**
 * 예약 상품 (2차 O2O 출장 스타일링) — 예약 1건에 SKU별로 몇 벌 가져가는지
 * 1차 OrderItem과 같은 역할
 *
 * 미반납 수량 = quantity - soldQty - returnedQty → 반납 확인 / 반납 지연 알림 대상
 * 옷 최대 개수(일반 5 / VIP 10)는 예약의 quantity 합계로 검사
 */
@Entity
@Table(name = "reservation_item",
        uniqueConstraints = @UniqueConstraint(columnNames = {"reservation_id", "option_id"}))
public class ReservationItem extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 객체 참조 (B) — 예약과 같이 생성되는 예약의 일부
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reservation_id", nullable = false)
    private Reservation reservation;

    // ID 참조 (A) — 상품 카탈로그는 다른 영역
    @Column(name = "option_id", nullable = false)
    private Long optionId;

    // 가져간 수량
    @Column(name = "quantity", nullable = false)
    private int quantity;

    // 현장 구매 수량 (현장 결제 성공 시)
    @Column(name = "sold_qty", nullable = false)
    private int soldQty;

    // 반납 확인 수량 (BO 반납 검수 시, 정상+불량)
    @Column(name = "returned_qty", nullable = false)
    private int returnedQty;
}
```

---

## Entity 상세 — 외부 연동 로그

### OutboundApiLog

```java
/**
 * 외부 API 호출 로그 (아웃바운드, append-only)
 * PG / 배송 / 알림 / 인증 Mock 호출 기록
 *
 * 기록 주체: external-mock 구현체 (OutboundApiLogWriter, 별도 트랜잭션)
 * 민감정보: 전화번호는 마스킹, 인증번호·카드번호 등은 남기지 않음
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "outbound_api_log")
public class OutboundApiLog extends BaseLogEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 연관 주문 ID (인증·알림처럼 주문과 무관한 호출은 null)
    @Column(name = "order_id")
    private Long orderId;

    // 호출 대상 시스템
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "api_type", nullable = false, length = 30)
    private ExternalApiType apiType;

    @Column(name = "request_body", columnDefinition = "TEXT")
    private String requestBody;

    @Column(name = "response_body", columnDefinition = "TEXT")
    private String responseBody;

    @Column(name = "status_code")
    private Integer statusCode;

    private OutboundApiLog(ExternalApiType apiType, Long orderId,
                           String requestBody, String responseBody, Integer statusCode) {
        if (apiType == null) {
            throw new IllegalArgumentException("apiType은 필수입니다.");
        }
        this.apiType = apiType;
        this.orderId = orderId;
        this.requestBody = requestBody;
        this.responseBody = responseBody;
        this.statusCode = statusCode;
    }

    /** 주문과 무관한 호출 (인증, 알림 등) */
    public static OutboundApiLog of(ExternalApiType apiType, String requestBody,
                                    String responseBody, Integer statusCode) {
        return new OutboundApiLog(apiType, null, requestBody, responseBody, statusCode);
    }

    /** 주문 연관 호출 (PG, 배송) */
    public static OutboundApiLog ofOrder(ExternalApiType apiType, Long orderId, String requestBody,
                                         String responseBody, Integer statusCode) {
        if (orderId == null) {
            throw new IllegalArgumentException("orderId는 필수입니다.");
        }
        return new OutboundApiLog(apiType, orderId, requestBody, responseBody, statusCode);
    }
}
```

### InboundApiLog

```java
/**
 * 외부 API 수신 로그 (인바운드, append-only)
 * 외부 시스템으로부터 수신된 콜백/이벤트 기록 (배송 상태 콜백 등)
 */
@Entity
@Table(name = "inbound_api_log")
public class InboundApiLog extends BaseLogEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 연관 주문 ID
    @Column(name = "order_id")
    private Long orderId;

    // 호출 출처 시스템 (DELIVERY, PG 등)
    @Column(name = "api_source", nullable = false, length = 30)
    private String apiSource;

    @Column(name = "request_body", columnDefinition = "TEXT")
    private String requestBody;

    @Column(name = "response_body", columnDefinition = "TEXT")
    private String responseBody;

    @Column(name = "status_code")
    private Integer statusCode;
}
```

---

## 연관관계 요약

### B — 객체 참조 (5개)

| 자식 → 부모 | 매핑 | 이유 |
|-------------|------|------|
| OrderItem → Order | `@ManyToOne(LAZY)` | 주문과 같이 생성, 주문 없이 의미 없음, 주문 상세에서 항상 같이 조회 (1차/2차 공통) |
| CartItem → Cart | `@ManyToOne(LAZY)` | 장바구니의 일부 (1차) |
| ReservationItem → Reservation | `@ManyToOne(LAZY)` | 예약과 같이 생성되는 예약의 일부 (2차) |
| MemberProfile → Member | `@OneToOne(LAZY)` | 회원가입 때 같이 생성 (FK가 member_profile 쪽 → LAZY 정상 동작) |
| ProductOption → Product | `@ManyToOne(LAZY)` | 상품과 같이 등록, 옵션 표시 시 상품명이 항상 필요 |

### A — ID 참조 (나머지 전부)

| 관계 | 해당 기준 |
|------|----------|
| Order → Member, Reservation → Member, Cart → Member, Wishlist → Member | 각자 따로 살아감 |
| Order → Reservation (2차 FIELD) | 1차 ↔ 2차 다른 영역 |
| Payment → Order, Delivery → Order | 다른 업무 영역 (상태가 따로 바뀜) |
| Inventory → ProductOption | 락이 걸리는 대상 |
| StylistSchedule → Stylist, Reservation → StylistSchedule / Stylist | 락이 걸리는 대상 (일정 중복 예약 방지) / 각자 따로 살아감 |
| Product → Category, Category → 상위 Category | 각자 따로 살아감 (기준 정보) |
| Stylist → Admin (담당 매니저) | 각자 따로 살아감 |
| CartItem / OrderItem / ReservationItem → ProductOption | 상품 카탈로그는 다른 영역 |
| InventoryLog, OrderHistory, ProductHistory, Wishlist, Outbound/InboundApiLog | 이력/로그 |

> 부모 쪽 컬렉션(예: `Order.items`)은 없음 — 주문 상품은 `OrderItem`을 order로 조회(fetch join)
> 컬렉션 + cascade(애그리거트 루트 저장)가 필요하면 OrderService 구현 시 결정

---

## 주요 주의사항

| 항목 | 내용 |
|------|------|
| `order` 테이블명 | SQL 예약어 → `@Table(name = "orders")` |
| `@Version` | Inventory / Order / StylistSchedule — DB 직접 수정 시 `version = version + 1` 필수 |
| 공통 Audit 칸 | JPA Auditing 자동 기록 — Service에서 세팅 금지 |
| 전화번호 | `phone`은 AES256 암호화(복호화 가능, 화면 표시용), `phone_hash`는 HMAC-SHA256(중복체크/검색, 키는 환경변수) |
| 이력 테이블 | INSERT만 허용 (ProductHistory, OrderItem, OrderHistory, InventoryLog, Api 로그, Wishlist) |
| ALL LAZY | 객체 참조 5개 모두 LAZY — 트랜잭션 밖 접근 시 LazyInitializationException 주의 |
| Enum 저장 | `@Enumerated(EnumType.STRING)` + `@JdbcTypeCode(SqlTypes.VARCHAR)` — ORDINAL 사용 금지, DB는 VARCHAR (Hibernate 6.2+는 MySQL에서 DB ENUM 타입을 기대 → validate 실패 방지. DB ENUM은 값 추가마다 ALTER 필요해서 안 씀) |
| 금액 | `BigDecimal` + DECIMAL(15,2) — 비교는 `compareTo`(equals는 scale까지 비교), 나눗셈·비율 계산 후 `BusinessPolicy.MONEY_SCALE`/`MONEY_ROUNDING`으로 원 단위 확정 (V12) |
