package com.gyeol.shop.sales;

import com.gyeol.shop.order.Order;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/** 기간은 모두 주문한 시각으로 찾고, from은 포함하고 until은 포함하지 않습니다. */
public interface SalesRepository extends Repository<Order, Long> {

    /** 주문 한 건의 금액. paid는 쿠폰 할인과 적립금을 뺀 결제 금액이고, refunded는 완료한 반품만 더합니다. */
    record OrderAmount(Instant orderedAt, boolean canceled, long paid, long couponDiscount, long usedPoints,
                       long refunded) {
    }

    /** returned는 완료한 반품만 세고 교환은 세지 않습니다. */
    record ReturnCount(long delivered, long returned) {
    }

    /** sold는 반품을 뺀 수량, amount는 그 수량의 판매가 합계(쿠폰 할인과 적립금을 빼기 전)입니다. */
    record ProductSales(Long productId, String brand, String name, long sold, long returned, long amount) {
    }

    record StockLine(Long productId, String brand, String name, String size, int stock) {
    }

    @Query("""
            select new com.gyeol.shop.sales.SalesRepository$OrderAmount(
                o.orderedAt,
                case when o.status = com.gyeol.shop.order.OrderStatus.CANCELED then true else false end,
                o.totalPrice, o.discountPrice, o.usedPoints,
                (select coalesce(sum(r.refundPrice), 0) from OrderReturn r
                 where r.orderItem.order = o and r.status = com.gyeol.shop.order.ReturnStatus.COMPLETED))
            from Order o
            where o.orderedAt >= :from and o.orderedAt < :until
            """)
    List<OrderAmount> findOrderAmounts(Instant from, Instant until);

    @Query("""
            select new com.gyeol.shop.sales.SalesRepository$ReturnCount(
                coalesce(sum(i.quantity), 0), coalesce(sum(i.returnedQuantity), 0))
            from OrderItem i
            where i.order.orderedAt >= :from and i.order.orderedAt < :until
              and i.order.status = com.gyeol.shop.order.OrderStatus.DELIVERED
            """)
    ReturnCount countReturns(Instant from, Instant until);

    /** 주문 뒤에 이름이 바뀐 상품도 한 줄로 모으도록 지금 상품 정보를 씁니다. */
    @Query("""
            select new com.gyeol.shop.sales.SalesRepository$ProductSales(
                p.id, b.name, p.name, sum(i.quantity - i.returnedQuantity), sum(i.returnedQuantity),
                sum(cast(i.unitPrice as long) * (i.quantity - i.returnedQuantity)))
            from OrderItem i join Product p on p.id = i.productId join p.brand b
            where i.order.orderedAt >= :from and i.order.orderedAt < :until
              and i.order.status <> com.gyeol.shop.order.OrderStatus.CANCELED
            group by p.id, b.name, p.name
            having sum(i.quantity - i.returnedQuantity) > 0
            order by sum(i.quantity - i.returnedQuantity) desc,
                     sum(cast(i.unitPrice as long) * (i.quantity - i.returnedQuantity)) desc, p.id desc
            """)
    List<ProductSales> findTopProducts(Instant from, Instant until, Limit limit);

    /** 판매 중인 상품만 봅니다. 재고가 적은 순서이고, 같으면 많이 팔린 상품이 앞섭니다. */
    @Query("""
            select new com.gyeol.shop.sales.SalesRepository$StockLine(p.id, b.name, p.name, o.size, o.stock)
            from ProductOption o join o.product p join p.brand b
            where p.onSale and o.stock between :min and :max
            order by o.stock, p.salesCount desc, o.id
            """)
    List<StockLine> findStock(int min, int max, Limit limit);

    @Query("select count(o) from ProductOption o where o.product.onSale and o.stock between :min and :max")
    long countStock(int min, int max);
}
