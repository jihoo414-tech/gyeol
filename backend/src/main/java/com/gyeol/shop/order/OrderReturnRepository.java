package com.gyeol.shop.order;

import java.time.Instant;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface OrderReturnRepository extends JpaRepository<OrderReturn, Long> {

    @Query("select r.orderItem.order.id from OrderReturn r where r.id = :id")
    Optional<Long> findOrderId(Long id);

    @EntityGraph(attributePaths = "orderItem.order")
    @Query("select r from OrderReturn r where :status is null or r.status = :status")
    Page<OrderReturn> findAllByStatus(ReturnStatus status, Pageable pageable);

    /** since 뒤에 배송이 끝난 주문에서 완료된 반품의 환불 금액 합계 */
    @Query("""
            select coalesce(sum(r.refundPrice), 0) from OrderReturn r join r.orderItem i join i.order o
            where o.member.id = :memberId and o.deliveredAt >= :since and r.status = COMPLETED""")
    long sumRefundPriceOfDelivered(Long memberId, Instant since);
}
