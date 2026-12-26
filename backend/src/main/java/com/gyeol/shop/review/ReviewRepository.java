package com.gyeol.shop.review;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    @EntityGraph(attributePaths = "member")
    Page<Review> findByProductIdOrderByIdDesc(Long productId, Pageable pageable);

    @EntityGraph(attributePaths = "member")
    Optional<Review> findByMemberIdAndProductId(Long memberId, Long productId);

    Optional<Review> findByIdAndMemberId(Long id, Long memberId);

    /** 리뷰가 없으면 null입니다. */
    @Query("select avg(r.rating) from Review r where r.product.id = :productId")
    Double averageRating(Long productId);
}
