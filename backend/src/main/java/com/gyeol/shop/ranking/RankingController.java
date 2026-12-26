package com.gyeol.shop.ranking;

import com.gyeol.shop.product.Category;
import com.gyeol.shop.product.ProductController.ProductSummary;
import java.time.Instant;
import java.util.List;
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
        return rankingRepository.findRanking(Instant.now().minus(period.getDuration()), category, SIZE).stream()
                .map(r -> new RankingItem(ProductSummary.from(r.getProduct()), r.getSold()))
                .toList();
    }
}
