package com.gyeol.shop.product;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ProductOptionRepository extends JpaRepository<ProductOption, Long> {

    /** 항상 id 순서로 잠가서 여러 상품을 동시에 주문해도 교착 상태를 줄입니다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from ProductOption o where o.id in :ids order by o.id")
    List<ProductOption> findAllForUpdate(Collection<Long> ids);

    @Query("select o.id from ProductOption o where o.product.id = :productId and o.size = :size")
    Optional<Long> findIdByProductAndSize(Long productId, String size);

    boolean existsByIdAndProductBrandId(Long id, Long brandId);

    @Query("select count(o) > 0 from ProductOption o where o.product.id = :productId and o.stock > 0")
    boolean existsInStock(Long productId);

    /** 지금 판매를 시작한 한정 발매 상품의 옵션이면 그 상품 번호를 돌려줍니다. */
    @Query("select p.id from ProductOption o join o.product p where o.id = :optionId and p.release.opensAt <= :now")
    Optional<Long> findOpenedLimitedProductId(Long optionId, Instant now);
}
