package com.gyeol.shop.recommend;

import com.gyeol.shop.product.Product;
import com.gyeol.shop.product.ProductController.ProductSummary;
import com.gyeol.shop.product.SubCategory;
import com.gyeol.shop.recommend.RecommendRepository.Taste;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 본 상품, 찜, 구매 기록에서 관심 있는 하위 분류와 브랜드를 찾아 아직 사거나 찜하지 않은 상품을 고릅니다. */
@Service
@RequiredArgsConstructor
public class RecommendService {

    private static final int SIZE = 8;
    private static final int VIEW_WEIGHT = 1;
    private static final int WISH_WEIGHT = 2;
    private static final int PURCHASE_WEIGHT = 3;
    /** 취향이 바뀌면 추천도 바뀌도록 찜과 구매는 최근 것만 봅니다. */
    private static final Limit RECENT = Limit.of(20);
    private static final int MAX_INTERESTS = 3;
    private static final int MAX_BRANDS = 3;

    private final RecommendRepository recommendRepository;

    /** interests는 추천의 바탕이 된 하위 분류로, 관심이 큰 순서입니다. 기록이 없으면 둘 다 비어 있습니다. */
    public record Recommendation(List<SubCategory> interests, List<ProductSummary> products) {
    }

    /** averagePrice는 이 하위 분류에서 관심을 보인 상품의 평균 가격입니다. */
    private record Interest(SubCategory subCategory, int weight, int averagePrice) {
    }

    /** 로그인하지 않았으면 memberId가 null이고, 본 상품만으로 고릅니다. viewedIds는 최근에 본 순서입니다. */
    @Transactional(readOnly = true)
    public Recommendation recommend(Long memberId, List<Long> viewedIds) {
        Map<Long, Integer> weights = new LinkedHashMap<>();
        viewedIds.stream().distinct().forEach(id -> weights.merge(id, VIEW_WEIGHT, Integer::sum));
        if (memberId != null) {
            recommendRepository.findWishedIds(memberId, RECENT).forEach(id -> weights.merge(id, WISH_WEIGHT, Integer::sum));
            recommendRepository.findBoughtIds(memberId, RECENT).forEach(id -> weights.merge(id, PURCHASE_WEIGHT, Integer::sum));
        }
        if (weights.isEmpty()) {
            return new Recommendation(List.of(), List.of());
        }

        Instant now = Instant.now();
        // 무게가 같으면 더 최근에 관심을 보인 쪽이 앞에 오도록 기록 순서로 정렬해 둡니다.
        List<Long> order = List.copyOf(weights.keySet());
        List<Taste> tastes = recommendRepository.findTastes(order, now).stream()
                .sorted(Comparator.comparingInt(t -> order.indexOf(t.productId()))).toList();
        List<Long> brandIds = heaviest(tastes, weights, Taste::brandId, MAX_BRANDS);
        List<Interest> interests = heaviest(tastes, weights, Taste::subCategory, MAX_INTERESTS).stream()
                .map(sub -> interest(sub, tastes, weights)).toList();

        Map<Interest, List<Product>> candidates = new LinkedHashMap<>();
        for (Interest interest : interests) {
            candidates.put(interest, recommendRepository.findForMember(memberId, interest.subCategory().getCategory(),
                    interest.subCategory(), brandIds, interest.averagePrice(), viewedIds, now, Limit.of(SIZE * MAX_INTERESTS)));
        }
        // 이미 본 상품은 최근 본 상품에도 나오므로 새 상품으로 다 채우지 못했을 때만 넣습니다.
        Set<Long> viewed = Set.copyOf(viewedIds);
        Map<Long, Product> picked = new LinkedHashMap<>();
        pick(picked, candidates, p -> !viewed.contains(p.getId()));
        pick(picked, candidates, p -> true);
        return new Recommendation(interests.stream().map(Interest::subCategory).toList(),
                picked.values().stream().map(ProductSummary::from).toList());
    }

    private static <K> List<K> heaviest(List<Taste> tastes, Map<Long, Integer> weights, Function<Taste, K> key, int limit) {
        Map<K, Integer> sums = new LinkedHashMap<>();
        tastes.forEach(t -> sums.merge(key.apply(t), weights.get(t.productId()), Integer::sum));
        return sums.entrySet().stream().sorted(Map.Entry.<K, Integer>comparingByValue().reversed())
                .limit(limit).map(Map.Entry::getKey).toList();
    }

    private static Interest interest(SubCategory subCategory, List<Taste> tastes, Map<Long, Integer> weights) {
        List<Taste> same = tastes.stream().filter(t -> t.subCategory() == subCategory).toList();
        return new Interest(subCategory, same.stream().mapToInt(t -> weights.get(t.productId())).sum(),
                (int) same.stream().mapToInt(Taste::price).average().orElseThrow());
    }

    /**
     * 관심의 크기에 비례해 자리를 나눕니다. 무게를 (이미 고른 수 + 1)로 나눈 값이 가장 큰 관심에서 하나씩 고르므로,
     * 가장 큰 관심이 앞에 오면서도 한 하위 분류가 자리를 모두 차지하지 않습니다.
     */
    private static void pick(Map<Long, Product> picked, Map<Interest, List<Product>> candidates,
                             Predicate<Product> allowed) {
        Map<Interest, Integer> taken = new HashMap<>();
        while (picked.size() < SIZE) {
            Function<Interest, Stream<Product>> left = interest -> candidates.get(interest).stream()
                    .filter(p -> allowed.test(p) && !picked.containsKey(p.getId()));
            Interest next = null;
            for (Interest interest : candidates.keySet()) {
                if (left.apply(interest).findAny().isPresent()
                        && (next == null || share(interest, taken) > share(next, taken))) {
                    next = interest;
                }
            }
            if (next == null) {
                return;
            }
            Product product = left.apply(next).findFirst().orElseThrow();
            picked.put(product.getId(), product);
            taken.merge(next, 1, Integer::sum);
        }
    }

    private static double share(Interest interest, Map<Interest, Integer> taken) {
        return (double) interest.weight() / (taken.getOrDefault(interest, 0) + 1);
    }
}
