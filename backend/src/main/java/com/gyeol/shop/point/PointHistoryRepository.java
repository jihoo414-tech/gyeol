package com.gyeol.shop.point;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface PointHistoryRepository extends JpaRepository<PointHistory, Long> {

    Page<PointHistory> findByMemberId(Long memberId, Pageable pageable);

    /** 이 상품의 리뷰로 받아서 아직 갖고 있는 적립금 */
    @Query("select coalesce(sum(h.amount), 0) from PointHistory h where h.member.id = :memberId and h.productId = :productId")
    long reviewPoints(Long memberId, Long productId);
}
