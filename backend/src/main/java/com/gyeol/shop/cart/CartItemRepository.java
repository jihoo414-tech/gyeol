package com.gyeol.shop.cart;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {

    @EntityGraph(attributePaths = {"option.product.brand"})
    List<CartItem> findByMemberIdOrderByIdDesc(Long memberId);

    long countByMemberId(Long memberId);

    @Query("select c.id from CartItem c where c.member.id = :memberId and c.option.id = :optionId")
    Optional<Long> findIdByOption(Long memberId, Long optionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CartItem c where c.id = :id and c.member.id = :memberId")
    Optional<CartItem> findForUpdate(Long id, Long memberId);

    @Modifying
    @Query("delete from CartItem c where c.id = :id and c.member.id = :memberId")
    void deleteByIdAndMember(Long id, Long memberId);

    /** 주문 버튼을 두 번 눌러도 한 번만 주문되도록 장바구니 행을 잠급니다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CartItem c where c.member.id = :memberId and c.id in :ids order by c.id")
    List<CartItem> findAllForUpdate(Long memberId, Collection<Long> ids);
}
