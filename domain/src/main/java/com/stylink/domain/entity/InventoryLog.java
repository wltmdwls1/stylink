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

/**
 * 재고 수량 이동 이력 (append-only) — "몇 개가 어디서 어디로, 무엇 때문에"
 * 한 벌씩 추적하지 않으므로 원인 주문/예약을 함께 남김 (입고 등 원인 없으면 둘 다 null)
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "inventory_log")
public class InventoryLog extends BaseLogEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "inventory_id", nullable = false)
    private Long inventoryId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "previous_status", nullable = false, length = 20)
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
}
