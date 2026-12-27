package com.gyeol.shop.recommend;

import com.gyeol.shop.product.Category;
import com.gyeol.shop.product.Product;
import com.gyeol.shop.product.SubCategory;
import com.gyeol.shop.product.TimeSale;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

public interface RecommendRepository extends Repository<Product, Long> {

    /**
     * 분류나 브랜드가 같은 상품을 찾습니다. 하위 분류가 같은 상품, 분류만 같은 상품, 브랜드만 같은 상품 순서이고,
     * 그 안에서는 브랜드가 같은 상품, 가격이 가까운 상품, 많이 팔린 상품 순서입니다. 살 수 없는 상품(판매 중지, 전체 품절)은 뺍니다.
     */
    @EntityGraph(attributePaths = "brand")
    @Query("""
            select p from Product p
            where p.onSale and p.id <> :productId and (p.category = :category or p.brand.id = :brandId)
              and exists (select o.id from ProductOption o where o.product = p and o.stock > 0)
            order by case when p.subCategory = :subCategory then 0 when p.category = :category then 1 else 2 end,
                     case when p.brand.id = :brandId then 0 else 1 end,
                     abs(""" + TimeSale.PRICE_AT_NOW + """
                     - :price), p.salesCount desc, p.id desc
            """)
    List<Product> findSimilar(Long productId, Category category, SubCategory subCategory, Long brandId,
                              int price, Instant now, Limit limit);

    @EntityGraph(attributePaths = "brand")
    List<Product> findByIdInAndOnSaleTrue(Collection<Long> ids);

    /** 최근에 찜한 순서 */
    @Query("select w.product.id from Wish w where w.member.id = :memberId order by w.id desc")
    List<Long> findWishedIds(Long memberId, Limit limit);

    /** 최근에 산 순서. 취소했거나 모두 반품한 상품은 마음에 든 것이 아니므로 뺍니다. */
    @Query("""
            select i.productId from OrderItem i
            where i.order.member.id = :memberId and i.order.status not in (OrderStatus.CANCELED, OrderStatus.PAYMENT_PENDING, OrderStatus.PAYMENT_FAILED)
              and i.returnedQuantity < i.quantity
            group by i.productId order by max(i.id) desc
            """)
    List<Long> findBoughtIds(Long memberId, Limit limit);

    /** 관심을 보인 상품의 특징. 지금은 팔지 않는 상품도 취향을 알려 주므로 넣습니다. */
    @Query("""
            select new com.gyeol.shop.recommend.RecommendRepository$Taste(p.id, p.subCategory, p.brand.id,""" + TimeSale.PRICE_AT_NOW + """
            )
            from Product p where p.id in :productIds
            """)
    List<Taste> findTastes(Collection<Long> productIds, Instant now);

    record Taste(Long productId, SubCategory subCategory, Long brandId, int price) {
    }

    /**
     * 분류가 같은 상품을 아직 보지 않은 상품, 하위 분류가 같은 상품, 관심 브랜드 상품, 가격이 가까운 상품,
     * 많이 팔린 상품 순서로 찾습니다. 살 수 없는 상품과 이미 찜했거나 산 상품은 뺍니다(반품한 상품도 빼고, 취소한 상품은 넣음).
     * 로그인하지 않았으면 memberId가 null이고 찜과 구매 조건은 걸리지 않습니다.
     */
    @EntityGraph(attributePaths = "brand")
    @Query("""
            select p from Product p
            where p.onSale and p.category = :category
              and exists (select o.id from ProductOption o where o.product = p and o.stock > 0)
              and not exists (select w.id from Wish w where w.product = p and w.member.id = :memberId)
              and not exists (select i.id from OrderItem i where i.productId = p.id
                  and i.order.member.id = :memberId and i.order.status not in (OrderStatus.CANCELED, OrderStatus.PAYMENT_PENDING, OrderStatus.PAYMENT_FAILED))
            order by case when p.id in :viewedIds then 1 else 0 end,
                     case when p.subCategory = :subCategory then 0 else 1 end,
                     case when p.brand.id in :brandIds then 0 else 1 end,
                     abs(""" + TimeSale.PRICE_AT_NOW + """
                     - :price), p.salesCount desc, p.id desc
            """)
    List<Product> findForMember(Long memberId, Category category, SubCategory subCategory, Collection<Long> brandIds,
                                int price, Collection<Long> viewedIds, Instant now, Limit limit);
}
