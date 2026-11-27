package com.stylink.domain.entity;

import com.stylink.domain.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 예약 상품 (2차 O2O 출장 스타일링) — 예약 1건에 SKU별로 몇 벌 가져가는지
 * 1차 OrderItem과 같은 역할
 *
 * 미반납 수량 = quantity - soldQty - returnedQty → 반납 확인 / 반납 지연 알림 대상
 * 옷 최대 개수(일반 5 / VIP 10)는 예약의 quantity 합계로 검사
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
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
