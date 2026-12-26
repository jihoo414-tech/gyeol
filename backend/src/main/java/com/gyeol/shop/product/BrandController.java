package com.gyeol.shop.product;

import com.gyeol.shop.common.ApiException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/brands")
@RequiredArgsConstructor
public class BrandController {

    private final BrandRepository brandRepository;

    public record BrandSummary(Long id, String name, long productCount) {
    }

    /** categories는 이 브랜드가 지금 파는 상품의 분류입니다. */
    public record BrandDetail(Long id, String name, List<Category> categories) {
    }

    @GetMapping
    public List<BrandSummary> list() {
        return brandRepository.findAllInShop().stream()
                .map(b -> new BrandSummary(b.getId(), b.getName(), b.getProductCount())).toList();
    }

    @GetMapping("/{id}")
    public BrandDetail detail(@PathVariable Long id) {
        Brand brand = brandRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("브랜드를 찾을 수 없습니다."));
        return new BrandDetail(brand.getId(), brand.getName(), brandRepository.findCategoriesInShop(id));
    }
}
