package com.gyeol.shop.order;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface OrderRepository extends JpaRepository<Order, Long> {

    List<Order> findByMemberIdOrderByIdDesc(Long memberId);

    Optional<Order> findByIdAndMemberId(Long id, Long memberId);

    boolean existsByMemberIdAndStatusAndItemsProductId(Long memberId, OrderStatus status, Long productId);

    /** 취소 버튼을 두 번 눌러도 재고가 한 번만 돌아오도록 주문 행을 잠급니다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.id = :id and o.member.id = :memberId")
    Optional<Order> findForUpdate(Long id, Long memberId);
}
