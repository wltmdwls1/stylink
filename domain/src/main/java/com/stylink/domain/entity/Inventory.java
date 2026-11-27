package com.stylink.domain.entity;

import com.stylink.domain.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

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
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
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
