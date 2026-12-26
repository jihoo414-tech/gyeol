package com.gyeol.shop.cart;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {

    @EntityGraph(attributePaths = {"option.product.brand"})
    List<CartItem> findByMemberIdOrderByIdDesc(Long memberId);

    Optional<CartItem> findByMemberIdAndOptionId(Long memberId, Long optionId);

    Optional<CartItem> findByIdAndMemberId(Long id, Long memberId);

    /** 주문 버튼을 두 번 눌러도 한 번만 주문되도록 장바구니 행을 잠급니다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CartItem c where c.member.id = :memberId and c.id in :ids order by c.id")
    List<CartItem> findAllForUpdate(Long memberId, Collection<Long> ids);
}
