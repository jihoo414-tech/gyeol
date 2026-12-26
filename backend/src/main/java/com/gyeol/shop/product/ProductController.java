package com.gyeol.shop.product;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.common.PageResponse;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductRepository productRepository;

    public record ProductSummary(Long id, String brand, String name, Category category,
                                 int listPrice, int discountRate, int salePrice, String colorHex,
                                 String imageId, Double averageRating, long reviewCount, ReleaseInfo release) {
        public static ProductSummary from(Product p) {
            return new ProductSummary(p.getId(), p.getBrand().getName(), p.getName(), p.getCategory(),
                    p.getListPrice(), p.getDiscountRate(), p.getSalePrice(), p.getColorHex(),
                    p.getMainImageId(), p.getAverageRating(), p.getReviewCount(), ReleaseInfo.from(p));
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
                                             @RequestParam(defaultValue = "") String q,
                                             @RequestParam(defaultValue = "POPULAR") ProductSort sort,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 60) {
            throw ApiException.badRequest("페이지 정보가 올바르지 않습니다.");
        }
        var pageable = PageRequest.of(page, size, sort.getSort().and(Sort.by(Sort.Direction.DESC, "id")));
        return PageResponse.from(productRepository.search(category, toPattern(q), pageable).map(ProductSummary::from));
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
