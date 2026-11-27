package com.stylink.domain.repository;

import com.stylink.domain.entity.MemberProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * 회원 체형/사이즈 프로필 (2차 스타일링 참고)
 */
public interface MemberProfileRepository extends JpaRepository<MemberProfile, Long> {

    Optional<MemberProfile> findByMemberId(Long memberId);
}
