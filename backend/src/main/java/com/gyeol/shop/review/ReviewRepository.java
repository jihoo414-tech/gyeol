package com.gyeol.shop.review;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    @EntityGraph(attributePaths = "member")
    Page<Review> findByProductId(Long productId, Pageable pageable);

    @EntityGraph(attributePaths = "member")
    Optional<Review> findByMemberIdAndProductId(Long memberId, Long productId);

    boolean existsByMemberIdAndProductId(Long memberId, Long productId);

    /** 사진을 동시에 올려도 장수 제한을 지키도록 리뷰 행을 잠급니다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Review r where r.id = :id and r.member.id = :memberId")
    Optional<Review> findForUpdate(Long id, Long memberId);

    /** 리뷰가 없으면 null입니다. */
    @Query("select avg(r.rating) from Review r where r.product.id = :productId")
    Double averageRating(Long productId);
}
