package com.stylink.domain.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 상품 판매 상태 (1차/2차 공통)
 * 품절은 상태가 아님 — 옵션(SKU)별 재고 수량(available_qty)으로 판단
 * fo-api 목록/상세/주문/찜/예약은 ON_SALE만 대상, 변경은 bo-api(Admin)만
 */
@Getter
@RequiredArgsConstructor
public enum ProductStatus {

    ON_SALE("판매중"),
    STOPPED("판매중지");   // 노출/주문 중단 — 이미 들어온 주문·예약은 그대로 진행

    private final String description;
}
