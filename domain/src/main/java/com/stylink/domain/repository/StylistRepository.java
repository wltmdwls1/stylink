package com.stylink.domain.repository;

import com.stylink.domain.entity.Stylist;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 스타일리스트 (2차)
 */
public interface StylistRepository extends JpaRepository<Stylist, Long> {

    Optional<Stylist> findByEmail(String email);
    List<Stylist> findByManagerId(Long managerId);
}
