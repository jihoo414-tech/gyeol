package com.gyeol.shop.product;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface BrandRepository extends JpaRepository<Brand, Long> {

    Optional<Brand> findByName(String name);

    /** 관리자 화면용. 판매 중인 상품이 없는 브랜드도 찾습니다. */
    Page<Brand> findByNameContaining(String name, Pageable pageable);

    /** 판매 중인 상품이 있는 브랜드만 이름순으로 찾습니다. */
    @Query("""
            select b.id as id, b.name as name, count(p) as productCount
            from Product p join p.brand b
            where p.onSale
            group by b.id, b.name
            order by b.name
            """)
    List<BrandCount> findAllInShop();

    @Query("select distinct p.category from Product p where p.onSale and p.brand.id = :brandId")
    List<Category> findCategoriesInShop(Long brandId);

    interface BrandCount {
        Long getId();

        String getName();

        long getProductCount();
    }
}
