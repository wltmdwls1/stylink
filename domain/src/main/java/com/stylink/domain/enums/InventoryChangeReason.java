package com.stylink.domain.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import static com.stylink.domain.enums.InventoryStatus.*;

/**
 * 재고 상태 변경 이유 (이벤트 타입) — InventoryLog.reason 에서 사용
 * reason마다 상태 이동(from → to)이 하나로 정해져 있음 → InventoryLog는 reason에서 상태를 꺼내 채움
 * (reason과 상태가 어긋난 로그가 생기지 않도록)
 */
@Getter
@RequiredArgsConstructor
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
