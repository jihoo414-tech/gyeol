package com.gyeol.shop.recommend;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.product.Product;
import com.gyeol.shop.product.ProductController.ProductSummary;
import com.gyeol.shop.product.ProductRepository;
import com.gyeol.shop.recommend.RecommendService.Recommendation;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/products")
@RequiredArgsConstructor
public class RecommendController {

    private static final Limit SIMILAR_SIZE = Limit.of(8);
    /** 화면(lib/recent.ts)이 기억하는 개수보다 작으면 안 됩니다. */
    private static final int MAX_RECENT = 20;

    private final ProductRepository productRepository;
    private final RecommendRepository recommendRepository;
    private final RecommendService recommendService;

    @GetMapping("/{id}/similar")
    @Transactional(readOnly = true)
    public List<ProductSummary> similar(@PathVariable Long id) {
        Product product = productRepository.findById(id).filter(Product::isOnSale)
                .orElseThrow(() -> ApiException.notFound("상품을 찾을 수 없습니다."));
        Instant now = Instant.now();
        return recommendRepository.findSimilar(product.getId(), product.getCategory(), product.getSubCategory(),
                product.getBrand().getId(), product.priceAt(now), now, SIMILAR_SIZE).stream()
                .map(ProductSummary::from).toList();
    }

    /** 본 상품의 id는 브라우저가 기억합니다. 받은 순서대로 돌려주고, 없거나 판매를 중지한 상품은 뺍니다. */
    @GetMapping("/recent")
    @Transactional(readOnly = true)
    public List<ProductSummary> recent(@RequestParam List<Long> ids) {
        checkSize(ids);
        return recommendRepository.findByIdInAndOnSaleTrue(ids).stream()
                .sorted(Comparator.comparingInt(p -> ids.indexOf(p.getId())))
                .map(ProductSummary::from).toList();
    }

    /** 회원마다 다른 홈 화면의 추천. ids는 브라우저가 기억하는 본 상품이고, 로그인하지 않았으면 그것만으로 고릅니다. */
    @GetMapping("/recommended")
    public Recommendation recommended(@AuthenticationPrincipal LoginMember member,
                                      @RequestParam(defaultValue = "") List<Long> ids) {
        checkSize(ids);
        return recommendService.recommend(member == null ? null : member.getId(), ids);
    }

    private static void checkSize(List<Long> ids) {
        if (ids.size() > MAX_RECENT) {
            throw ApiException.badRequest("상품은 한 번에 %d개까지 볼 수 있습니다.".formatted(MAX_RECENT));
        }
    }
}
