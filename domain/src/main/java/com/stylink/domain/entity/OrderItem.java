package com.stylink.domain.entity;

import com.stylink.domain.entity.base.BaseLogEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 주문 상품 (append-only — 생성 후 변경 없음, 1차 ONLINE / 2차 FIELD 공통)
 * 주문 시점의 상품명·옵션·단가를 스냅샷으로 저장
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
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
