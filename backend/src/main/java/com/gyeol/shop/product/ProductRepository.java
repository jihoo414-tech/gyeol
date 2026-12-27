package com.gyeol.shop.product;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ProductRepository extends JpaRepository<Product, Long> {

    /**
     * 상점에 보이는 상품을 분류와 검색어로 고르는 조건. 목록과 필터 항목이 같은 조건을 씁니다.
     * timeSale이 true면 now에 타임세일 중인 상품만 고릅니다.
     * 브랜드 이름은 상품마다 연결해서 비교하지 않고, 맞는 브랜드를 한 번만 찾아 둡니다.
     */
    String IN_CATEGORY = """
            p.onSale and (:category is null or p.category = :category)
              and (lower(p.name) like :pattern escape '!' or p.brand.id in (
                  select m.id from Brand m where lower(m.name) like :pattern escape '!'))
              and (:timeSale = false or""" + TimeSale.ACTIVE_AT_NOW + ") ";

    String IN_SHOP = IN_CATEGORY + " and (:subCategory is null or p.subCategory = :subCategory) ";

    /** 분류 안에 상품이 있는 하위 분류. 순서는 정하지 않습니다. */
    @Query("select distinct p.subCategory from Product p where " + IN_CATEGORY
            + " and (:brandId is null or p.brand.id = :brandId)")
    List<SubCategory> findSubCategories(Category category, String pattern, Long brandId, boolean timeSale, Instant now);

    /**
     * brandIds와 sizes가 비어 있으면 그 조건은 보지 않습니다. 사이즈는 재고가 있는 것만 찾습니다.
     * 가격은 now의 판매가로 찾고, 가격순 정렬(ProductSort)도 now를 씁니다.
     */
    @EntityGraph(attributePaths = "brand")
    @Query("select p from Product p where " + IN_SHOP + " and " + TimeSale.PRICE_AT_NOW + """
              between :minPrice and :maxPrice
              and (:#{#brandIds.isEmpty()} = true or p.brand.id in :brandIds)
              and (:#{#sizes.isEmpty()} = true or exists (
                  select o.id from ProductOption o where o.product = p and o.stock > 0 and o.size in :sizes))
            """)
    Page<Product> search(Category category, SubCategory subCategory, String pattern,
                         Collection<Long> brandIds, Collection<String> sizes, int minPrice, int maxPrice,
                         boolean timeSale, Instant now, Pageable pageable);

    @Query("select distinct b from Product p join p.brand b where " + IN_SHOP + " order by b.name")
    List<Brand> findBrands(Category category, SubCategory subCategory, String pattern, boolean timeSale, Instant now);

    @Query("select distinct o.size from ProductOption o join o.product p where o.stock > 0 and " + IN_SHOP
            + " and (:brandId is null or p.brand.id = :brandId)")
    List<String> findSizesInStock(Category category, SubCategory subCategory, String pattern, Long brandId,
                                  boolean timeSale, Instant now);

    @Query("select min(" + TimeSale.PRICE_AT_NOW + ") as min, max(" + TimeSale.PRICE_AT_NOW + ") as max"
            + " from Product p where " + IN_SHOP
            + " and (:brandId is null or p.brand.id = :brandId)")
    PriceRange findPriceRange(Category category, SubCategory subCategory, String pattern, Long brandId,
                              boolean timeSale, Instant now);

    /** 판매 중인 상품의 발매 시각만 읽습니다. 발매 시각이 null이어도 상품이 없는 것과 구분되도록 번호도 함께 읽습니다. */
    @Query("select p.id as id, p.release.opensAt as opensAt from Product p where p.id = :id and p.onSale")
    Optional<ReleaseTime> findReleaseOnSale(Long id);

    /** 한정 발매가 아니면 null입니다. */
    interface ReleaseTime {
        Long getId();

        Instant getOpensAt();
    }

    /** 상품이 하나도 없으면 둘 다 null입니다. */
    interface PriceRange {
        Integer getMin();

        Integer getMax();
    }

    /** 관리 화면용. 판매를 중지한 상품도 찾습니다. brandId나 approval이 null이면 그 조건은 보지 않습니다. */
    @EntityGraph(attributePaths = "brand")
    @Query("""
            select p from Product p
            where (lower(p.name) like :pattern escape '!' or lower(p.brand.name) like :pattern escape '!')
              and (:brandId is null or p.brand.id = :brandId)
              and (:approval is null or p.approval = :approval)
            """)
    Page<Product> searchAll(String pattern, Long brandId, ProductApproval approval, Pageable pageable);

    /** 승인과 거절이 겹쳐도 하나만 되도록 상품 행을 잠급니다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id = :id")
    Optional<Product> findForUpdate(Long id);

    boolean existsByIdAndBrandId(Long id, Long brandId);

    @EntityGraph(attributePaths = {"brand", "options"})
    Optional<Product> findWithDetailsById(Long id);

    /** 넘긴 상품 가운데 지금 판매 중인 상품 */
    @Query("select p.id from Product p where p.id in :ids and p.onSale")
    Set<Long> findOnSaleIds(Collection<Long> ids);

    /** 주문을 취소하거나 반품할 때는 음수를 넘깁니다. */
    @Modifying
    @Query("update Product p set p.salesCount = p.salesCount + :quantity where p.id = :id")
    void changeSalesCount(Long id, int quantity);
}
