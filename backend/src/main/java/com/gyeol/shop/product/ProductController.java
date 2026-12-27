package com.gyeol.shop.product;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.common.PageResponse;
import com.gyeol.shop.product.FilterOptionService.FilterOptions;
import java.time.Instant;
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
    private final FilterOptionService filterOptionService;

    /** 할인율과 판매가는 응답을 만든 시각의 값입니다. 타임세일 중이면 세일 값입니다. */
    public record ProductSummary(Long id, Long brandId, String brand, String name, Category category,
                                 SubCategory subCategory, int listPrice, int discountRate, int salePrice,
                                 String colorHex, String imageId, Double averageRating, long reviewCount,
                                 ReleaseInfo release, TimeSaleInfo timeSale) {
        public static ProductSummary from(Product p) {
            Instant now = Instant.now();
            return new ProductSummary(p.getId(), p.getBrand().getId(), p.getBrand().getName(), p.getName(),
                    p.getCategory(), p.getSubCategory(), p.getListPrice(), p.discountRateAt(now), p.priceAt(now),
                    p.getColorHex(), p.getMainImageId(), p.getAverageRating(), p.getReviewCount(),
                    ReleaseInfo.from(p), TimeSaleInfo.at(p, now));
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

    @GetMapping
    @Transactional(readOnly = true)
    public PageResponse<ProductSummary> list(@RequestParam(required = false) Category category,
                                             @RequestParam(required = false) SubCategory subCategory,
                                             @RequestParam(defaultValue = "") String q,
                                             @RequestParam(defaultValue = "") List<Long> brandId,
                                             @RequestParam(defaultValue = "0") int minPrice,
                                             @RequestParam(defaultValue = "" + Integer.MAX_VALUE) int maxPrice,
                                             @RequestParam(defaultValue = "false") boolean timeSale,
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
        // 전체 상품을 이 순서로 보여 주면 아직 시작하지 않은 세일이 드러납니다.
        if (sort == ProductSort.ENDING_SOON && !timeSale) {
            throw ApiException.badRequest("마감 임박순은 타임세일 상품에서만 쓸 수 있습니다.");
        }
        // List<String>으로 받으면 Spring이 "S,M" 같은 사이즈 하나를 쉼표에서 나누므로 원래 값을 그대로 읽습니다.
        var sizes = params.getOrDefault("sizes", List.of()).stream().filter(s -> !s.isBlank()).toList();
        var pageable = PageRequest.of(page, size, sort.getSort().and(Sort.by(Sort.Direction.DESC, "id")));
        return PageResponse.from(productRepository
                .search(category, subCategory, toPattern(q), brandId, sizes, minPrice, maxPrice, timeSale,
                        Instant.now(), pageable)
                .map(ProductSummary::from));
    }

    /** 이미 고른 필터와 상관없이 분류, 하위 분류, 검색어, 브랜드 화면, 세일 화면 안에서 고를 수 있는 항목을 모두 돌려줍니다. */
    @GetMapping("/filters")
    public FilterOptions filters(@RequestParam(required = false) Category category,
                                 @RequestParam(required = false) SubCategory subCategory,
                                 @RequestParam(defaultValue = "") String q,
                                 @RequestParam(required = false) Long brandId,
                                 @RequestParam(defaultValue = "false") boolean timeSale) {
        return filterOptionService.get(category, subCategory, toPattern(q), brandId, timeSale);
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
