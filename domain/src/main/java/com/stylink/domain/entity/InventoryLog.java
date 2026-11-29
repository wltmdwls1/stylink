package com.stylink.domain.entity;

import com.stylink.domain.entity.base.BaseLogEntity;
import com.stylink.domain.enums.InventoryChangeReason;
import com.stylink.domain.enums.InventoryStatus;
import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.EnumSet;
import java.util.Set;

import static com.stylink.domain.enums.InventoryChangeReason.*;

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
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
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
