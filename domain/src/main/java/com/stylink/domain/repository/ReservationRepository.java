package com.stylink.domain.repository;

import com.stylink.domain.entity.Reservation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 예약 (2차)
 * 반납 지연 배치 대상 조회는 사용자가 @Query로 추가
 */
public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    List<Reservation> findByMemberIdOrderByIdDesc(Long memberId);
    List<Reservation> findByStylistId(Long stylistId);
}
