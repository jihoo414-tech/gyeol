package com.gyeol.shop.recommend;

import com.gyeol.shop.product.Category;
import com.gyeol.shop.product.Product;
import com.gyeol.shop.product.SubCategory;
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
                     abs(p.salePrice - :price), p.salesCount desc, p.id desc
            """)
    List<Product> findSimilar(Long productId, Category category, SubCategory subCategory, Long brandId,
                              int price, Limit limit);

    @EntityGraph(attributePaths = "brand")
    List<Product> findByIdInAndOnSaleTrue(Collection<Long> ids);
}
