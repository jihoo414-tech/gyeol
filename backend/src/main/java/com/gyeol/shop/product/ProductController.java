package com.gyeol.shop.product;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.common.PageResponse;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductRepository productRepository;

    public record ProductSummary(Long id, Long brandId, String brand, String name, Category category,
                                 SubCategory subCategory, int listPrice, int discountRate, int salePrice,
                                 String colorHex, String imageId, Double averageRating, long reviewCount,
                                 ReleaseInfo release) {
        public static ProductSummary from(Product p) {
            return new ProductSummary(p.getId(), p.getBrand().getId(), p.getBrand().getName(), p.getName(),
                    p.getCategory(), p.getSubCategory(), p.getListPrice(), p.getDiscountRate(), p.getSalePrice(),
                    p.getColorHex(), p.getMainImageId(), p.getAverageRating(), p.getReviewCount(),
                    ReleaseInfo.from(p));
        }
    }

    public record OptionResponse(Long id, String size, int stock) {
        static OptionResponse from(ProductOption o) {
            return new OptionResponse(o.getId(), o.getSize(), o.getStock());
        }
    }

    public record ProductDetail(ProductSummary product, String description, List<OptionResponse> options,
                                List<String> imageIds) {
    }

    public record BrandOption(Long id, String name) {
    }

    /**
     * 상품 목록에서 고를 수 있는 필터 항목. 상품이 없으면 가격은 null입니다.
     * subCategories는 다른 하위 분류로 옮길 수 있게 지금 고른 하위 분류와 상관없이 모두 넣습니다.
     */
    public record FilterOptions(List<SubCategory> subCategories, List<BrandOption> brands, List<String> sizes, Integer minPrice, Integer maxPrice) {
    }

    @GetMapping
    @Transactional(readOnly = true)
    public PageResponse<ProductSummary> list(@RequestParam(required = false) Category category,
                                             @RequestParam(required = false) SubCategory subCategory,
                                             @RequestParam(defaultValue = "") String q,
                                             @RequestParam(defaultValue = "") List<Long> brandId,
                                             @RequestParam(defaultValue = "0") int minPrice,
                                             @RequestParam(defaultValue = "" + Integer.MAX_VALUE) int maxPrice,
                                             @RequestParam(defaultValue = "POPULAR") ProductSort sort,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size,
                                             @RequestParam MultiValueMap<String, String> params) {
        if (page < 0 || size < 1 || size > 60) {
            throw ApiException.badRequest("페이지 정보가 올바르지 않습니다.");
        }
        if (minPrice < 0 || minPrice > maxPrice) {
            throw ApiException.badRequest("가격 범위가 올바르지 않습니다.");
        }
        // List<String>으로 받으면 Spring이 "S,M" 같은 사이즈 하나를 쉼표에서 나누므로 원래 값을 그대로 읽습니다.
        var sizes = params.getOrDefault("sizes", List.of()).stream().filter(s -> !s.isBlank()).toList();
        var pageable = PageRequest.of(page, size, sort.getSort().and(Sort.by(Sort.Direction.DESC, "id")));
        return PageResponse.from(productRepository
                .search(category, subCategory, toPattern(q), brandId, sizes, minPrice, maxPrice, pageable)
                .map(ProductSummary::from));
    }

    /** 이미 고른 필터와 상관없이 분류, 하위 분류, 검색어, 브랜드 화면 안에서 고를 수 있는 항목을 모두 돌려줍니다. */
    @GetMapping("/filters")
    public FilterOptions filters(@RequestParam(required = false) Category category,
                                 @RequestParam(required = false) SubCategory subCategory,
                                 @RequestParam(defaultValue = "") String q,
                                 @RequestParam(required = false) Long brandId) {
        String pattern = toPattern(q);
        var subCategories = productRepository.findSubCategories(category, pattern, brandId).stream().sorted().toList();
        var brands = productRepository.findBrands(category, subCategory, pattern).stream()
                .filter(b -> brandId == null || b.getId().equals(brandId))
                .map(b -> new BrandOption(b.getId(), b.getName())).toList();
        var sizes = productRepository.findSizesInStock(category, subCategory, pattern, brandId).stream()
                .sorted(SizeOrder.INSTANCE).toList();
        var price = productRepository.findPriceRange(category, subCategory, pattern, brandId);
        return new FilterOptions(subCategories, brands, sizes, price.getMin(), price.getMax());
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    public ProductDetail detail(@PathVariable Long id) {
        Product product = productRepository.findWithDetailsById(id).filter(Product::isOnSale)
                .orElseThrow(() -> ApiException.notFound("상품을 찾을 수 없습니다."));
        return new ProductDetail(ProductSummary.from(product), product.getDescription(),
                product.getOptions().stream().map(OptionResponse::from).toList(),
                product.getImages().stream().map(ProductImage::getImageId).toList());
    }

    /** 검색어에 들어간 %, _ 를 일반 문자로 취급합니다. */
    static String toPattern(String q) {
        String escaped = q.strip().toLowerCase(Locale.ROOT)
                .replace("!", "!!").replace("%", "!%").replace("_", "!_");
        return "%" + escaped + "%";
    }
}
