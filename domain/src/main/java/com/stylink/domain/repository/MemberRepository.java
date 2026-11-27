package com.stylink.domain.repository;

import com.stylink.domain.entity.Member;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * 회원 (1차/2차 공통)
 */
public interface MemberRepository extends JpaRepository<Member, Long> {

    Optional<Member> findByEmail(String email);
    Optional<Member> findByPhoneHash(String phoneHash);
    boolean existsByEmail(String email);
    boolean existsByPhoneHash(String phoneHash);
}
