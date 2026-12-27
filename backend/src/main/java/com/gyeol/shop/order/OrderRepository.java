package com.gyeol.shop.order;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface OrderRepository extends JpaRepository<Order, Long> {

    List<Order> findByMemberIdOrderByIdDesc(Long memberId);

    Optional<Order> findByIdAndMemberId(Long id, Long memberId);

    boolean existsByIdAndMemberId(Long id, Long memberId);

    boolean existsByMemberIdAndStatusNotInAndItemsProductId(Long memberId, Collection<OrderStatus> statuses, Long productId);

    /** 배송이 끝난 이 상품을 하나라도 반품하지 않고 갖고 있는지 */
    @Query("""
            select count(i) > 0 from OrderItem i
            where i.order.member.id = :memberId and i.productId = :productId
              and i.shipment.status = OrderStatus.DELIVERED and i.returnedQuantity < i.quantity
            """)
    boolean keepsDelivered(Long memberId, Long productId);

    boolean existsByItemsImageId(String imageId);

    /** since부터 산 수량. 결제를 확인하는 중인 주문도 세고, 취소했거나 결제하지 못한 주문과 반품이 완료된 수량은 뺍니다. */
    @Query("""
            select coalesce(sum(i.quantity - i.returnedQuantity), 0) from OrderItem i
            where i.order.member.id = :memberId and i.productId = :productId
              and i.order.status not in (OrderStatus.CANCELED, OrderStatus.PAYMENT_FAILED)
              and i.order.orderedAt >= :since
            """)
    long countBought(Long memberId, Long productId, Instant since);

    /** 취소를 두 번 누르거나 취소와 배송 시작이 겹쳐도 하나만 되도록 주문 행을 잠급니다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.id = :id and o.member.id = :memberId")
    Optional<Order> findForUpdate(Long id, Long memberId);

    /** 관리자용. 회원을 가리지 않습니다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.id = :id")
    Optional<Order> findForUpdate(Long id);

    @Query("select o from Order o where :status is null or o.status = :status")
    Page<Order> findAllByStatus(OrderStatus status, Pageable pageable);

    /** since 뒤에 배송이 끝난 주문의 결제 금액 합계 */
    @Query("""
            select coalesce(sum(o.totalPrice), 0) from Order o
            where o.member.id = :memberId and o.status = DELIVERED and o.deliveredAt >= :since""")
    long sumDeliveredPrice(Long memberId, Instant since);

    record MemberPrice(Long memberId, long price) {
    }

    /** sumDeliveredPrice를 여러 회원에 대해 한 번에 구합니다. 해당하는 주문이 없는 회원은 빠집니다. */
    @Query("""
            select new com.gyeol.shop.order.OrderRepository$MemberPrice(o.member.id, sum(o.totalPrice)) from Order o
            where o.member.id in :memberIds and o.status = DELIVERED and o.deliveredAt >= :since
            group by o.member.id""")
    List<MemberPrice> sumDeliveredPrices(Collection<Long> memberIds, Instant since);
}
