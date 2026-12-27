package com.gyeol.shop.ranking;

import com.gyeol.shop.product.Category;
import com.gyeol.shop.product.Product;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface RankingRepository extends Repository<Product, Long> {

    /** sold는 취소한 주문과 반품한 수량을 뺀 판매 수량입니다. */
    record SoldProduct(Long productId, long sold) {
    }

    /**
     * since부터 하나라도 팔린 상품을 많이 팔린 순서로 찾습니다. 수량이 같으면 누적 판매량이 많은 상품이 앞섭니다.
     * 상품마다 판매 수량을 세면 상품 수만큼 느려지므로, 기간 안의 주문을 먼저 상품별로 모은 다음 상품과 연결합니다.
     */
    @Query("""
            select new com.gyeol.shop.ranking.RankingRepository$SoldProduct(p.id, s.sold)
            from (select i.productId as productId, sum(i.quantity - i.returnedQuantity) as sold
                  from OrderItem i
                  where i.order.orderedAt >= :since
                    and i.order.status not in (OrderStatus.CANCELED, OrderStatus.PAYMENT_PENDING, OrderStatus.PAYMENT_FAILED)
                  group by i.productId) s
            join Product p on p.id = s.productId
            where s.sold > 0 and p.onSale and (:category is null or p.category = :category)
            order by s.sold desc, p.salesCount desc, p.id desc
            """)
    List<SoldProduct> findSold(Instant since, Category category, Limit limit);

    /** 기간과 상관없이 누적 판매량이 많은 순서입니다. */
    @Query("""
            select p.id from Product p
            where p.onSale and (:category is null or p.category = :category)
            order by p.salesCount desc, p.id desc
            """)
    List<Long> findPopularIds(Category category, Limit limit);

    @EntityGraph(attributePaths = "brand")
    List<Product> findByIdIn(Collection<Long> ids);
}
