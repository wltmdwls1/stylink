package com.stylink.domain.repository;

import com.stylink.domain.entity.ReservationItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 예약 상품 — 출장에 들고 가는 옷 (2차)
 */
public interface ReservationItemRepository extends JpaRepository<ReservationItem, Long> {

    List<ReservationItem> findByReservationId(Long reservationId);
}
