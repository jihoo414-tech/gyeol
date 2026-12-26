package com.gyeol.shop.ranking;

import com.gyeol.shop.product.Category;
import com.gyeol.shop.product.Product;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface RankingRepository extends Repository<Product, Long> {

    interface RankedProduct {
        Product getProduct();

        long getSold();
    }

    /** 기간 안에 팔린 수량 순서이고 취소한 주문과 반품한 수량은 뺍니다. 수량이 같으면 누적 판매량이 많은 상품이 앞섭니다. */
    @Query("""
            select p as product,
                   (select coalesce(sum(i.quantity - i.returnedQuantity), 0) from OrderItem i
                    where i.productId = p.id and i.order.orderedAt >= :since
                      and i.order.status <> com.gyeol.shop.order.OrderStatus.CANCELED) as sold
            from Product p
            where p.onSale and (:category is null or p.category = :category)
            order by sold desc, p.salesCount desc, p.id desc
            """)
    List<RankedProduct> findRanking(Instant since, Category category, Limit limit);
}
