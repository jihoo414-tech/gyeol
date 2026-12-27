package com.gyeol.shop.grade;

import com.gyeol.shop.member.GradeReader;
import com.gyeol.shop.member.MemberGrade;
import com.gyeol.shop.order.OrderRepository;
import com.gyeol.shop.order.OrderReturnRepository;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 최근 몇 달 안에 배송이 끝난 주문의 결제 금액으로 등급을 정합니다. 완료된 반품의 환불 금액은 뺍니다.
 * 저장하지 않고 필요할 때마다 계산하므로, 반품하거나 기간이 지나면 등급에 바로 반영됩니다.
 */
@Service
@RequiredArgsConstructor
public class GradeService implements GradeReader {

    private static final int PERIOD_MONTHS = 6;
    private static final ZoneId ZONE = ZoneId.of("Asia/Seoul");

    private final OrderRepository orderRepository;
    private final OrderReturnRepository returnRepository;

    public record Tier(MemberGrade grade, String label, long minPurchasePrice, int pointRate) {
        static Tier from(MemberGrade g) {
            return new Tier(g, g.getLabel(), g.getMinPurchasePrice(), g.getPointRate());
        }
    }

    /** tiers는 낮은 등급부터 담습니다. */
    public record GradeResponse(MemberGrade grade, long purchasePrice, int periodMonths, List<Tier> tiers) {
    }

    @Override
    @Transactional(readOnly = true)
    public MemberGrade gradeOf(Long memberId) {
        return MemberGrade.of(purchasePrice(memberId));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, MemberGrade> gradesOf(Collection<Long> memberIds) {
        Instant since = since();
        var prices = new HashMap<Long, Long>();
        memberIds.forEach(id -> prices.put(id, 0L));
        orderRepository.sumDeliveredPrices(memberIds, since)
                .forEach(sum -> prices.merge(sum.memberId(), sum.price(), Long::sum));
        returnRepository.sumRefundPricesOfDelivered(memberIds, since)
                .forEach(sum -> prices.merge(sum.memberId(), -sum.price(), Long::sum));
        return prices.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> MemberGrade.of(e.getValue())));
    }

    @Transactional(readOnly = true)
    public GradeResponse get(Long memberId) {
        long price = purchasePrice(memberId);
        return new GradeResponse(MemberGrade.of(price), price, PERIOD_MONTHS,
                Arrays.stream(MemberGrade.values()).map(Tier::from).toList());
    }

    private long purchasePrice(Long memberId) {
        Instant since = since();
        return orderRepository.sumDeliveredPrice(memberId, since)
                - returnRepository.sumRefundPriceOfDelivered(memberId, since);
    }

    private static Instant since() {
        return ZonedDateTime.now(ZONE).minusMonths(PERIOD_MONTHS).toInstant();
    }
}
