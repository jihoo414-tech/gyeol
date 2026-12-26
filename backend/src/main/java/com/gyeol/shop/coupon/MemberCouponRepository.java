package com.gyeol.shop.coupon;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface MemberCouponRepository extends JpaRepository<MemberCoupon, Long> {

    @EntityGraph(attributePaths = "coupon")
    List<MemberCoupon> findByMemberIdOrderByIdDesc(Long memberId);

    boolean existsByMemberIdAndCouponId(Long memberId, Long couponId);

    /** 쿠폰 한 장을 여러 주문에 동시에 쓰지 못하게 잠급니다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from MemberCoupon m where m.id = :id and m.member.id = :memberId")
    Optional<MemberCoupon> findForUpdate(Long id, Long memberId);
}
