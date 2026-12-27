package com.gyeol.shop.snap;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface SnapLikeRepository extends JpaRepository<SnapLike, Long> {

    boolean existsBySnapIdAndMemberId(Long snapId, Long memberId);

    /** 지운 줄 수를 돌려줍니다. */
    @Modifying
    @Query("delete from SnapLike l where l.snap.id = :snapId and l.member.id = :memberId")
    int deleteBySnapAndMember(Long snapId, Long memberId);
}
