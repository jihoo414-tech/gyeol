package com.gyeol.shop.product;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ProductRepository extends JpaRepository<Product, Long> {

    @EntityGraph(attributePaths = "brand")
    @Query("""
            select p from Product p
            where p.onSale and (:category is null or p.category = :category)
              and (lower(p.name) like :pattern escape '!' or lower(p.brand.name) like :pattern escape '!')
            """)
    Page<Product> search(Category category, String pattern, Pageable pageable);

    /** 관리자 화면용. 판매를 중지한 상품도 찾습니다. */
    @EntityGraph(attributePaths = "brand")
    @Query("""
            select p from Product p
            where lower(p.name) like :pattern escape '!' or lower(p.brand.name) like :pattern escape '!'
            """)
    Page<Product> searchAll(String pattern, Pageable pageable);

    @EntityGraph(attributePaths = {"brand", "options"})
    Optional<Product> findWithDetailsById(Long id);

    /** 주문을 취소하거나 반품할 때는 음수를 넘깁니다. */
    @Modifying
    @Query("update Product p set p.salesCount = p.salesCount + :quantity where p.id = :id")
    void changeSalesCount(Long id, int quantity);
}
