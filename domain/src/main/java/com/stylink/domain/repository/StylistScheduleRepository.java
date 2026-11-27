package com.stylink.domain.repository;

import com.stylink.domain.entity.StylistSchedule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 스타일리스트 일정 (2차)
 */
public interface StylistScheduleRepository extends JpaRepository<StylistSchedule, Long> {

    List<StylistSchedule> findByStylistIdAndIsBookedFalse(Long stylistId);
}
