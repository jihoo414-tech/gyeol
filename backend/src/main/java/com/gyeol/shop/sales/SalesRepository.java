package com.gyeol.shop.sales;

import com.gyeol.shop.order.Order;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/** 기간은 모두 주문한 시각으로 찾고, from은 포함하고 until은 포함하지 않습니다. day는 base부터 지난 날 수입니다. */
public interface SalesRepository extends Repository<Order, Long> {

    /**
     * 하루 치 주문의 금액 합계. 취소한 주문은 따로 모읍니다.
     * paid는 쿠폰 할인과 적립금을 뺀 결제 금액입니다.
     */
    record DailyAmount(int day, boolean canceled, long orderCount, long paid, long couponDiscount, long usedPoints) {
    }

    /** 하루 치 주문에서 완료한 반품의 환불 금액 합계 */
    record DailyRefund(int day, long refunded) {
    }

    /**
     * 상품 하나가 기간 안에 팔린 합계입니다. sold는 반품을 뺀 수량, amount는 그 수량의 판매가 합계(쿠폰 할인과 적립금을
     * 빼기 전)입니다. returned는 완료한 반품만 세고 교환은 세지 않습니다. delivered는 배송이 끝난 주문의 수량입니다.
     */
    record ProductAmount(Long productId, long sold, long returned, long amount, long delivered) {
        ProductAmount plus(ProductAmount other) {
            return new ProductAmount(productId, sold + other.sold, returned + other.returned, amount + other.amount,
                    delivered + other.delivered);
        }
    }

    record ProductName(Long id, String brand, String name) {
    }

    record StockLine(Long productId, String brand, String name, String size, int stock) {
    }

    /** 주문을 하나씩 가져오면 기간이 길 때 느리므로 DB에서 날짜별로 더합니다. */
    @Query("""
            select new com.gyeol.shop.sales.SalesRepository$DailyAmount(
                cast(timestampdiff(day, :base, o.orderedAt) as integer) as day,
                case when o.status = com.gyeol.shop.order.OrderStatus.CANCELED then true else false end as canceled,
                count(o), sum(o.totalPrice), sum(o.discountPrice), sum(o.usedPoints))
            from Order o
            where o.orderedAt >= :from and o.orderedAt < :until
              and o.status not in (OrderStatus.PAYMENT_PENDING, OrderStatus.PAYMENT_FAILED)
            group by day, canceled
            """)
    List<DailyAmount> sumDaily(Instant base, Instant from, Instant until);

    @Query("""
            select new com.gyeol.shop.sales.SalesRepository$DailyRefund(
                cast(timestampdiff(day, :base, r.orderItem.order.orderedAt) as integer) as day, sum(r.refundPrice))
            from OrderReturn r
            where r.orderItem.order.orderedAt >= :from and r.orderItem.order.orderedAt < :until
              and r.status = com.gyeol.shop.order.ReturnStatus.COMPLETED
              and r.orderItem.order.status not in (OrderStatus.CANCELED, OrderStatus.PAYMENT_PENDING, OrderStatus.PAYMENT_FAILED)
            group by day
            """)
    List<DailyRefund> sumDailyRefunds(Instant base, Instant from, Instant until);

    /** 많이 팔린 상품과 반품률에 함께 씁니다. 주문 상품을 모두 읽는 무거운 쿼리라서 한 번만 실행합니다. */
    @Query("""
            select new com.gyeol.shop.sales.SalesRepository$ProductAmount(
                i.productId, sum(i.quantity - i.returnedQuantity), sum(i.returnedQuantity),
                sum(cast(i.unitPrice as long) * (i.quantity - i.returnedQuantity)),
                sum(case when i.shipment.status = com.gyeol.shop.order.OrderStatus.DELIVERED then i.quantity else 0 end))
            from OrderItem i
            where i.order.orderedAt >= :from and i.order.orderedAt < :until
              and i.order.status not in (OrderStatus.CANCELED, OrderStatus.PAYMENT_PENDING, OrderStatus.PAYMENT_FAILED)
              and (:brandId is null or i.shipment.brand.id = :brandId)
            group by i.productId
            """)
    List<ProductAmount> sumByProduct(Instant from, Instant until, Long brandId);

    /**
     * 한 브랜드의 하루 치 판매가 합계. 쿠폰 할인과 적립금은 상점이 부담하는 것으로 보고 빼지 않습니다.
     * 배송이 주문마다 브랜드별로 하나라서 배송 수가 곧 이 브랜드의 주문 수입니다.
     */
    @Query("""
            select new com.gyeol.shop.sales.SalesRepository$DailyAmount(
                cast(timestampdiff(day, :base, i.order.orderedAt) as integer) as day,
                case when i.order.status = com.gyeol.shop.order.OrderStatus.CANCELED then true else false end as canceled,
                count(distinct i.shipment.id), sum(cast(i.unitPrice as long) * i.quantity), 0L, 0L)
            from OrderItem i
            where i.shipment.brand.id = :brandId and i.order.orderedAt >= :from and i.order.orderedAt < :until
              and i.order.status not in (OrderStatus.PAYMENT_PENDING, OrderStatus.PAYMENT_FAILED)
            group by day, canceled
            """)
    List<DailyAmount> sumDailyByBrand(Instant base, Instant from, Instant until, Long brandId);

    /** 고객이 실제로 돌려받은 금액이 아니라, 반품이 완료된 수량의 판매가 합계입니다. */
    @Query("""
            select new com.gyeol.shop.sales.SalesRepository$DailyRefund(
                cast(timestampdiff(day, :base, i.order.orderedAt) as integer) as day,
                sum(cast(i.unitPrice as long) * i.returnedQuantity))
            from OrderItem i
            where i.shipment.brand.id = :brandId and i.order.orderedAt >= :from and i.order.orderedAt < :until
              and i.order.status not in (OrderStatus.CANCELED, OrderStatus.PAYMENT_PENDING, OrderStatus.PAYMENT_FAILED)
            group by day
            """)
    List<DailyRefund> sumDailyRefundsByBrand(Instant base, Instant from, Instant until, Long brandId);

    /** 주문 뒤에 이름이 바뀌었어도 지금 이름을 찾습니다. */
    @Query("""
            select new com.gyeol.shop.sales.SalesRepository$ProductName(p.id, b.name, p.name)
            from Product p join p.brand b where p.id in :ids
            """)
    List<ProductName> findNames(Collection<Long> ids);

    /** 판매 중인 상품만 봅니다. 재고가 적은 순서이고, 같으면 많이 팔린 상품이 앞섭니다. */
    @Query("""
            select new com.gyeol.shop.sales.SalesRepository$StockLine(p.id, b.name, p.name, o.size, o.stock)
            from ProductOption o join o.product p join p.brand b
            where p.onSale and o.stock between :min and :max and (:brandId is null or p.brand.id = :brandId)
            order by o.stock, p.salesCount desc, o.id
            """)
    List<StockLine> findStock(int min, int max, Long brandId, Limit limit);

    @Query("""
            select count(o) from ProductOption o
            where o.product.onSale and o.stock between :min and :max
              and (:brandId is null or o.product.brand.id = :brandId)
            """)
    long countStock(int min, int max, Long brandId);
}
