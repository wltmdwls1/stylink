package com.stylink.domain.repository;

import com.stylink.domain.entity.Order;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 주문 (1차 온라인 / 2차 현장 판매)
 * fetch join, 배치 대상 조회(결제대기 만료/구매확정)는 사용자가 @Query로 추가
 */
public interface OrderRepository extends JpaRepository<Order, Long> {

    Optional<Order> findByOrderNumber(String orderNumber);
    List<Order> findByMemberIdOrderByIdDesc(Long memberId);
}
