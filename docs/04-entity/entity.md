# JPA Entity 설계서

> ERD를 기반으로 JPA Entity 클래스 구조를 정의합니다.
> 실제 구현은 이 문서를 참고하여 직접 작성합니다.

---

## 설계 원칙

| 항목 | 결정 | 이유 |
|------|------|------|
| 연관관계 방향 | **단방향 우선** | 불필요한 역방향 참조 제거, 복잡도 감소 |
| Fetch 전략 | **ALL LAZY** | N+1 문제는 JPQL fetch join으로 명시적 제어 |
| BaseEntity | **일반/로그 분리** | append-only 테이블에 불필요한 수정자 컬럼 제거 |
| 상태값 | **Enum + 한글 설명** | `private final String description` 패턴 |
| 낙관적 락 | **Inventory만 @Version** | 동시 RESERVED 중복 방지 핵심 |

---

## 공통 구조

### BaseEntity (일반 테이블용)

```java
@Getter
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class BaseEntity {

    @CreatedBy
    @Column(nullable = false, updatable = false, length = 50)
    private String createdBy;        // 작성자 — MEMBER:id / ADMIN:id / STYLIST:id / SYSTEM

    @CreatedDate
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt; // 작성일자

    @LastModifiedBy
    @Column(nullable = false, length = 50)
    private String updatedBy;        // 수정자

    @LastModifiedDate
    @Column(nullable = false)
    private LocalDateTime updatedAt; // 수정일자
}
```

> 4칸 모두 JPA Auditing 자동 처리 — Service에서 직접 세팅하지 않음 (V10)
> 작성자/수정자 값은 문자열 하나에 유형까지 포함 (member/admin/stylist ID가 겹치므로) — 별도 `_type` 칸 없음

---

### BaseLogEntity (append-only 테이블용)

```java
@Getter
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class BaseLogEntity {

    @CreatedBy
    @Column(nullable = false, updatable = false, length = 50)
    private String createdBy;        // 작성자

    @CreatedDate
    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt; // 작성일자
}
```

**적용 테이블:** `ProductHistory`, `OrderItem`, `OrderHistory`, `InventoryLog`, `OutboundApiLog`, `InboundApiLog`, `Wishlist`
> INSERT 전용 — 수정이 없으므로 수정자/수정일자 없음

---

### AuditingConfig

```java
@Configuration
@EnableJpaAuditing(auditorAwareRef = "auditorProvider")
public class JpaAuditingConfig {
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

### MemberStatus
```java
public enum MemberStatus {
    ACTIVE("정상"),
    WITHDRAWN("탈퇴");
}
```

### AuthStatus
```java
public enum AuthStatus {
    UNVERIFIED("인증대기"),
    VERIFIED("인증완료");
}
```

### MemberGrade
```java
public enum MemberGrade {
    NORMAL("일반회원", 5),   // 2차 출장 시 옷 최대 5벌
    VIP("VIP", 10);          // 최대 10벌 + 출장비 1회 무료

    private final String description;
    private final int maxStylingItems;
}
```

### AdminRole
```java
public enum AdminRole {
    SUPER_ADMIN("최고관리자"),
    MANAGER("매니저");
}
```

### InventoryStatus
```java
public enum InventoryStatus {
    AVAILABLE("판매가능"),
    RESERVED("예약됨"),
    IN_TRANSIT("이동중"),   // 2차 전용
    SOLD("판매완료"),
    UNSELLABLE("판매불가"); // 검수 불량 — 1차 반품 / 2차 반납 공통
}
```

### OrderStatus
```java
public enum OrderStatus {
    PENDING("결제대기"),
    PAID("결제완료"),
    IN_PREPARATION("상품준비중"),
    SHIPPED("배송중"),
    DELIVERED("배송완료"),
    PURCHASE_CONFIRMED("구매확정"),  // 1차 전용 — 배송완료 7일 경과(batch), 누적 구매금액 반영 (V8)
    FAILED("결제실패"),
    CANCELLED("주문취소"),
    RETURN_REQUESTED("반품요청"),
    RETURNED("반품완료");
}
```

### OrderType (V6)
```java
public enum OrderType {
    ONLINE("온라인"),   // 1차 — 결제 → 배송, 결제대기 만료 배치 대상
    FIELD("현장");      // 2차 — 출장 끝날 때 현장 결제 1회 (옷 + 출장비), 배송 없음, PAID에서 끝
}
```

### PaymentStatus
```java
public enum PaymentStatus {
    PENDING("결제대기"),
    SUCCESS("결제완료"),
    FAILED("결제실패"),
    CANCEL_REQUESTED("취소요청"),
    CANCELLED("취소완료"),
    REFUND_REQUESTED("환불요청"),
    REFUNDED("환불완료");
}
```

### DeliveryStatus
```java
public enum DeliveryStatus {
    READY("배송준비"),
    SHIPPED("배송중"),
    DELIVERED("배송완료"),
    RETURN_REQUESTED("반품요청"),
    RETURNED("반품완료");
}
```

### ApiType (OutboundApiLog용)
```java
public enum ApiType {
    PG("PG결제"),
    DELIVERY("배송"),
    NOTIFICATION("알림"),
    AUTH("본인인증");
}
```

### ApiSource (InboundApiLog용)
```java
public enum ApiSource {
    DELIVERY("배송"),
    STYLIST("스타일리스트"),
    NOTIFICATION("알림"),
    AUTH("인증");
}
```

---

## Entity 상세

---

### Category

```java
@Entity
@Table(name = "category")
public class Category extends BaseEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private Category parent;     // null = 대분류
}
```

**연관관계:** 자기참조 (대분류/중분류 2단계)
**특이사항:** children 컬렉션 없음 (단방향) — 하위 목록은 Repository에서 조회

---

### Member

```java
@Entity
@Table(name = "member")
public class Member extends BaseEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String email;

    @Column(nullable = false)
    private String password;                 // BCrypt 암호화

    @Column(nullable = false, length = 50)
    private String name;

    @Column(nullable = false, unique = true)
    private String phone;                    // AES256 암호화 저장

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MemberStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AuthStatus authStatus;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MemberGrade grade;

    @Column(nullable = false)
    private Long totalPurchaseAmount = 0L;

    @Column(nullable = false)
    private boolean freeTravelUsed = false;   // VIP 출장비 1회 무료 사용 여부 (V8)
}
```

**특이사항:**
- `password` → BCrypt 해시값 저장
- `phone` → AES256 암호화 저장, 응답 시 마스킹 처리 (010-****-5678)
- 스타일링 스펙 정보(height/weight 등)는 `MemberProfile`로 분리 — 2차 서비스에서만 사용
- Wishlist, Cart, Order와의 연관관계는 각 테이블에서 단방향으로 참조

---

### MemberProfile

```java
@Entity
@Table(name = "member_profile")
public class MemberProfile extends BaseEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false, unique = true)
    private Member member;

    @Column
    private Integer height;                  // 키 (cm)

    @Column
    private Integer weight;                  // 몸무게 (kg)

    @Column(length = 10)
    private String topSize;                  // 상의 사이즈 (S/M/L/XL 등)

    @Column(length = 10)
    private String bottomSize;               // 하의 사이즈
}
```

**특이사항:**
- 2차 O2O 출장 스타일링에서만 필요한 스타일링 스펙 정보
- 회원가입 시 빈 레코드로 생성, 이후 선택 입력
- 2차 예약 신청 시 ReservationService에서 필수 여부 체크

---

### Admin

```java
@Entity
@Table(name = "admin")
public class Admin extends BaseEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String email;

    @Column(nullable = false)
    private String password;                 // BCrypt 암호화

    @Column(nullable = false, length = 50)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AdminRole role;
}
```

---

### Product

```java
@Entity
@Table(name = "product")
public class Product extends BaseEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false)
    private Long price;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(length = 500)
    private String imageUrl;
}
```

**특이사항:**
- 현재 상품 정보(name, price 등)를 직접 보유
- 변경 시 변경 전 값을 `ProductHistory`에 INSERT 후 Product UPDATE
- 현재 상품 조회: `productRepository.findById(id)` — 필터 없이 바로 조회

---

### ProductHistory

```java
@Entity
@Table(name = "product_history")
public class ProductHistory extends BaseLogEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column(nullable = false, length = 100)
    private String name;                    // 변경 전 상품명

    @Column(nullable = false)
    private Long price;                     // 변경 전 가격

    @Column(columnDefinition = "TEXT")
    private String description;             // 변경 전 상품 설명

    @Column(length = 500)
    private String imageUrl;                // 변경 전 이미지
}
```

**append-only 이력 로그:**
- 상품 정보(name, price 등) 변경 시 변경 전 값을 INSERT
- 현재 값은 Product에 있으므로 isCurrent 불필요
- `BaseLogEntity` 적용 — 작성자(created_by), 작성일자(created_at)만 존재
- 용도: 관리자 분쟁 해결 — "언제 가격이 얼마였는가" 운영 기준 데이터

---

### ProductOption (SKU) — V9

```java
@Entity
@Table(name = "product_option",
    uniqueConstraints = @UniqueConstraint(columnNames = {"product_id", "color", "size"}))
public class ProductOption extends BaseEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(nullable = false, length = 30)
    private String color;                  // 예: 블랙

    @Column(nullable = false, length = 10)
    private String size;                   // 예: M
}
```

**특이사항:**
- 손님이 실제로 고르는 단위 (상품 + 컬러 + 사이즈)
- Inventory / CartItem / OrderItem / ReservationItem 모두 옵션을 참조
- 가격은 Product에 있음 (옵션별 가격 차이는 확장 포인트)

---

### Wishlist

```java
@Entity
@Table(name = "wishlist",
    uniqueConstraints = @UniqueConstraint(columnNames = {"member_id", "product_id"}))
public class Wishlist extends BaseEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Column
    private Integer quantity;              // nullable — 2차 예약 시 활성화

    @Column(length = 255)
    private String memo;                   // nullable — 2차 예약 시 활성화
}
```

**특이사항:** `quantity`, `memo` → 1차(온라인)에서는 null / 2차 예약 확정 시 입력

---

### Cart

```java
@Entity
@Table(name = "cart")
public class Cart extends BaseEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false, unique = true)
    private Member member;
}
```

**특이사항:** Member와 1:1 관계, CartItem은 CartItemRepository에서 cart_id로 조회

---

### CartItem

```java
@Entity
@Table(name = "cart_item",
    uniqueConstraints = @UniqueConstraint(columnNames = {"cart_id", "option_id"}))
public class CartItem extends BaseEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "cart_id", nullable = false)
    private Long cartId;

    @Column(name = "option_id", nullable = false)
    private Long optionId;                 // SKU 단위 (V9)

    @Column(nullable = false)
    private int quantity;                  // 같은 SKU 또 담으면 증가 (V9)
}
```

**특이사항:** 1차 전용

---

### Order ⭐

```java
@Entity
@Table(name = "orders")           // order는 SQL 예약어 → orders로 매핑
public class Order extends BaseEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 30)
    private String orderNo;        // 예: ORD-20260513-00001

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderType orderType;   // ONLINE(1차) / FIELD(2차) — V6

    private Long reservationId;    // 2차 FIELD일 때만 — 출장 예약 연결 (V6)

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private OrderStatus status;

    @Column(nullable = false)
    private Long totalPrice;
}
```

**특이사항:**
- 테이블명 `orders` — `order`는 SQL 예약어
- `orderNo` 생성 규칙: `ORD-{yyyyMMdd}-{5자리 시퀀스}`
- OrderItem, OrderHistory, Payment, Delivery는 각 Repository에서 order_id로 조회
- FIELD 주문은 Delivery 없음, `PENDING → PAID`(끝) / `FAILED`만 사용

---

### OrderItem

```java
@Entity
@Table(name = "order_item")
public class OrderItem extends BaseLogEntity {   // append-only

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "order_id", nullable = false)
    private Long orderId;

    @Column(name = "option_id", nullable = false)
    private Long optionId;                 // SKU 단위 (V9)

    @Column(nullable = false, length = 100)
    private String name;                   // 주문 시점 상품명 스냅샷

    @Column(nullable = false, length = 50)
    private String optionName;             // 주문 시점 옵션 스냅샷 "블랙 / M" (V9)

    @Column(nullable = false)
    private Long price;                    // 주문 시점 단가 스냅샷

    @Column(nullable = false)
    private int quantity;                  // (V9)
}
```

**특이사항:**
- `name`, `optionName`, `price` → 주문 당시 스냅샷 (상품 정보 변경돼도 유지, 고객 기준 진실)
- 주문 시점에 `Product.name`, `Product.price`, `ProductOption.color/size`를 복사해서 저장
- 1차 ONLINE / 2차 FIELD 공통

---

### OrderHistory

```java
@Entity
@Table(name = "order_history")
public class OrderHistory extends BaseLogEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private OrderStatus status;

    @Column(length = 255)
    private String description;
}
```

**특이사항:** append-only — `BaseLogEntity` 적용, 수정 없음

---

### Inventory ⭐ 핵심

```java
@Entity
@Table(name = "inventory")
public class Inventory extends BaseEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "option_id", nullable = false, unique = true)
    private Long optionId;                 // SKU당 1행 (V9)

    private int availableQty;              // AVAILABLE(판매가능)
    private int reservedQty;               // RESERVED(예약됨) — 1차/2차 공통
    private int inTransitQty;              // IN_TRANSIT(이동중) — 2차 전용
    private int unsellableQty;             // UNSELLABLE(판매불가) — 1차 반품 불량 / 2차 반납 불량

    @Version
    @Column(nullable = false)
    private Long version;
}
```

**특이사항:**
- V9(A-9): 옷 한 벌 = 1행 → **SKU 1행 + 상태별 수량 칸**. 상태 이동 = 수량을 칸에서 칸으로
- SOLD(판매완료)는 칸 없음 — 판매 수량은 OrderItem에서 계산
- 동시성 제어: 조건부 UPDATE(`WHERE available_qty >= n`) vs `@Version` — InventoryService 구현 시 결정
- DB CHECK로 음수 수량 최종 차단

---

### InventoryLog

```java
@Entity
@Table(name = "inventory_log")
public class InventoryLog extends BaseLogEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "inventory_id", nullable = false)
    private Long inventoryId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InventoryStatus previousStatus;   // 어느 칸에서

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InventoryStatus newStatus;        // 어느 칸으로

    private int quantity;                     // 옮겨진 수량, 항상 양수 (V9)

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private InventoryChangeReason reason;     // 이벤트 타입 Enum

    private Long orderId;                     // 원인 주문, nullable (V9)
    private Long reservationId;               // 원인 예약 (2차), nullable (V9)

    @Column(length = 255)
    private String description;               // 추가 맥락 (불량 사유 등)
}
```

**특이사항:** append-only — `BaseLogEntity` 적용. 한 벌씩 추적하지 않으므로 원인 주문/예약을 함께 남김

---

### Payment

```java
@Entity
@Table(name = "payment")
public class Payment extends BaseEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", nullable = false, unique = true)
    private Order order;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private PaymentStatus status;

    @Column(nullable = false)
    private Long amount;

    @Column(length = 100)
    private String pgTransactionId;        // Mock PG 거래 ID

    // [1차] 결제 실패 사유 (V5) — FAILED일 때만 값 있음, 원문은 outbound_api_log
    @Column(length = 50)
    private String failCode;               // PG 에러코드 그대로 / PG_CONNECTION_FAILED / PG_TIMEOUT

    @Column(length = 255)
    private String failMessage;
}
```

---

### Delivery

```java
@Entity
@Table(name = "delivery")
public class Delivery extends BaseEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", nullable = false, unique = true)
    private Order order;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private DeliveryStatus status;

    @Column(length = 50)
    private String trackingNo;             // Mock 운송장 번호

    @Column(nullable = false, length = 255)
    private String address;

    private LocalDateTime deliveredAt;     // 배송완료 시각 — 반품 가능 7일·구매확정 기준 (V8)
}
```

---

### OutboundApiLog

```java
@Entity
@Table(name = "outbound_api_log")
public class OutboundApiLog extends BaseLogEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ApiType apiType;

    @Column(columnDefinition = "JSON")
    private String requestBody;

    @Column(columnDefinition = "JSON")
    private String responseBody;

    @Column
    private Integer statusCode;

    @Column(nullable = false)
    private Boolean success;

    @Column(length = 50)
    private String relatedId;              // 관련 주문번호 / 예약번호

    @Column(nullable = false)
    private LocalDateTime calledAt;
}
```

---

### InboundApiLog

```java
@Entity
@Table(name = "inbound_api_log")
public class InboundApiLog extends BaseLogEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ApiSource source;

    @Column(columnDefinition = "JSON")
    private String requestBody;

    @Column(columnDefinition = "JSON")
    private String responseBody;

    @Column
    private Integer statusCode;

    @Column(nullable = false)
    private Boolean success;

    @Column(length = 50)
    private String relatedId;

    @Column(nullable = false)
    private LocalDateTime receivedAt;
}
```

---

## 연관관계 요약

| Entity | 연관관계 | 대상 | 방향 |
|--------|---------|------|------|
| Category | @ManyToOne | Category (self) | 단방향 |
| MemberProfile | @OneToOne | Member | 단방향 |
| Product | @ManyToOne | Category | 단방향 |
| ProductHistory | @ManyToOne | Product | 단방향 |
| Wishlist | @ManyToOne | Member, Product | 단방향 |
| Cart | @OneToOne | Member | 단방향 |
| ProductOption | N:1 (ID 참조) | Product | 단방향 (V9) |
| CartItem | N:1 (ID 참조) | Cart, ProductOption | 단방향 (V9) |
| Order | @ManyToOne | Member | 단방향 |
| OrderItem | N:1 (ID 참조) | Order, ProductOption | 단방향 (V9) |
| OrderHistory | @ManyToOne | Order | 단방향 |
| Inventory | 1:1 (ID 참조) | ProductOption | 단방향 (V9) |
| InventoryLog | N:1 (ID 참조) | Inventory (+ order_id / reservation_id 값만) | 단방향 (V9) |
| Payment | @OneToOne | Order | 단방향 |
| Delivery | @OneToOne | Order | 단방향 |

---

## 주요 주의사항

| 항목 | 내용 |
|------|------|
| `order` 테이블명 | SQL 예약어 → `@Table(name = "orders")` 필수 |
| `@Version` | Inventory 전용 — 임의 수정 절대 금지 |
| 전화번호 암호화 | Service에서 AES256 암호화 후 저장, 조회 시 복호화 + 마스킹 |
| ProductHistory | append-only 이력 로그 — INSERT만 허용, 현재 값은 Product에서 조회 |
| ALL LAZY | @OneToOne도 LAZY 적용 — 프록시 객체 주의 |
| Enum 저장 | `@Enumerated(EnumType.STRING)` — ORDINAL 절대 사용 금지 |
