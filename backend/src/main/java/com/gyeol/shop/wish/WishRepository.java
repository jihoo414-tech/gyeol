package com.gyeol.shop.wish;

import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface WishRepository extends JpaRepository<Wish, Long> {

    @EntityGraph(attributePaths = {"product.brand"})
    List<Wish> findByMemberIdOrderByIdDesc(Long memberId);

    @Query("select w.product.id from Wish w where w.member.id = :memberId and w.product.onSale")
    List<Long> findOnSaleProductIds(Long memberId);

    boolean existsByMemberIdAndProductId(Long memberId, Long productId);

    @Modifying
    @Query("delete from Wish w where w.member.id = :memberId and w.product.id = :productId")
    void deleteByMemberAndProduct(Long memberId, Long productId);
}
