package com.gyeol.shop.order;

import com.gyeol.shop.order.OrderRepository.MemberPrice;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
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
    /** brandId가 null이면 모든 브랜드에서 찾습니다. */
    @Query("""
            select r from OrderReturn r
            where (:status is null or r.status = :status)
              and (:brandId is null or r.orderItem.shipment.brand.id = :brandId)""")
    Page<OrderReturn> findAllByStatus(ReturnStatus status, Long brandId, Pageable pageable);

    @Query("select count(r) > 0 from OrderReturn r where r.id = :id and r.orderItem.shipment.brand.id = :brandId")
    boolean existsInBrand(Long id, Long brandId);

    /** since 뒤에 배송이 끝난 주문에서 완료된 반품의 환불 금액 합계 */
    @Query("""
            select coalesce(sum(r.refundPrice), 0) from OrderReturn r join r.orderItem i join i.order o
            where o.member.id = :memberId and o.deliveredAt >= :since and r.status = COMPLETED""")
    long sumRefundPriceOfDelivered(Long memberId, Instant since);

    /** sumRefundPriceOfDelivered를 여러 회원에 대해 한 번에 구합니다. 반품이 없는 회원은 빠집니다. */
    @Query("""
            select new com.gyeol.shop.order.OrderRepository$MemberPrice(o.member.id, sum(r.refundPrice))
            from OrderReturn r join r.orderItem i join i.order o
            where o.member.id in :memberIds and o.deliveredAt >= :since and r.status = COMPLETED
            group by o.member.id""")
    List<MemberPrice> sumRefundPricesOfDelivered(Collection<Long> memberIds, Instant since);
}
