package com.gyeol.shop.ranking;

import com.gyeol.shop.product.Category;
import com.gyeol.shop.product.Product;
import com.gyeol.shop.product.ProductController.ProductSummary;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/rankings")
@RequiredArgsConstructor
public class RankingController {

    private static final Limit SIZE = Limit.of(20);

    private final RankingRepository rankingRepository;

    /** sold는 기간 안에 팔린 수량입니다. */
    public record RankingItem(ProductSummary product, long sold) {
    }

    @GetMapping
    @Transactional(readOnly = true)
    public List<RankingItem> ranking(@RequestParam(defaultValue = "WEEKLY") RankingPeriod period,
                                     @RequestParam(required = false) Category category) {
        var sold = new LinkedHashMap<Long, Long>();
        rankingRepository.findSold(Instant.now().minus(period.getDuration()), category, SIZE)
                .forEach(s -> sold.put(s.productId(), s.sold()));
        // 팔린 상품이 모자라면 팔리지 않은 상품을 누적 판매량 순서로 채웁니다.
        if (sold.size() < SIZE.max()) {
            rankingRepository.findPopularIds(category, SIZE).stream().filter(id -> !sold.containsKey(id))
                    .limit(SIZE.max() - sold.size()).toList().forEach(id -> sold.put(id, 0L));
        }
        var products = rankingRepository.findByIdIn(sold.keySet()).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        return sold.entrySet().stream()
                .map(e -> new RankingItem(ProductSummary.from(products.get(e.getKey())), e.getValue()))
                .toList();
    }
}
