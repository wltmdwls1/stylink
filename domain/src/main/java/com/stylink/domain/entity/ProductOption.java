package com.stylink.domain.entity;

import com.stylink.domain.entity.base.BaseEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 상품 옵션 (SKU) — 손님이 실제로 고르는 단위 (상품 + 컬러 + 사이즈)
 * 예: 베이직 티셔츠 / 블랙 / M
 *
 * 재고(Inventory)는 옵션당 1행
 * 가격은 Product에 있음 (옵션별 가격 차이는 확장 포인트)
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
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
