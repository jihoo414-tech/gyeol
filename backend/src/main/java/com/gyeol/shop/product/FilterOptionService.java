package com.gyeol.shop.product;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * 상품 목록에서 고를 수 있는 필터 항목. 목록을 열 때마다 상품과 사이즈를 모두 훑으면 느려서 잠시 기억해 둡니다.
 * 상품이나 재고를 바꾸면 항목에는 최대 1분 늦게 나타납니다. 목록의 상품, 가격, 재고는 기억하지 않고 바로 보여 줍니다.
 */
@Service
public class FilterOptionService {

    private static final Duration KEEP = Duration.ofMinutes(1);
    /** 검색어마다 따로 기억하므로 개수를 제한합니다. */
    private static final int MAX_KEPT = 1000;

    private final ProductRepository productRepository;
    /** 같은 항목을 한꺼번에 요청해도 DB는 한 번만 조회합니다. */
    private final LoadingCache<Scope, FilterOptions> cache =
            Caffeine.newBuilder().expireAfterWrite(KEEP).maximumSize(MAX_KEPT).build(this::load);

    public record BrandOption(Long id, String name) {
    }

    /**
     * 상품이 없으면 가격은 null입니다.
     * subCategories는 다른 하위 분류로 옮길 수 있게 지금 고른 하위 분류와 상관없이 모두 넣습니다.
     */
    public record FilterOptions(List<SubCategory> subCategories, List<BrandOption> brands, List<String> sizes,
                                Integer minPrice, Integer maxPrice) {
    }

    private record Scope(Category category, SubCategory subCategory, String pattern, Long brandId,
                         boolean timeSale) {
    }

    public FilterOptionService(ProductRepository productRepository) {
        this.productRepository = productRepository;
    }

    /** pattern은 ProductController.toPattern으로 만든 검색 조건입니다. */
    FilterOptions get(Category category, SubCategory subCategory, String pattern, Long brandId, boolean timeSale) {
        return cache.get(new Scope(category, subCategory, pattern, brandId, timeSale));
    }

    private FilterOptions load(Scope s) {
        Instant now = Instant.now();
        var subCategories = productRepository.findSubCategories(s.category(), s.pattern(), s.brandId(), s.timeSale(), now)
                .stream().sorted().toList();
        var brands = productRepository.findBrands(s.category(), s.subCategory(), s.pattern(), s.timeSale(), now)
                .stream().filter(b -> s.brandId() == null || b.getId().equals(s.brandId()))
                .map(b -> new BrandOption(b.getId(), b.getName())).toList();
        var sizes = productRepository.findSizesInStock(s.category(), s.subCategory(), s.pattern(), s.brandId(),
                s.timeSale(), now).stream().sorted(SizeOrder.INSTANCE).toList();
        var price = productRepository.findPriceRange(s.category(), s.subCategory(), s.pattern(), s.brandId(),
                s.timeSale(), now);
        return new FilterOptions(subCategories, brands, sizes, price.getMin(), price.getMax());
    }
}
