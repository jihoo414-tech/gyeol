package com.gyeol.shop.settlement;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.common.PageResponse;
import com.gyeol.shop.order.Shipment;
import com.gyeol.shop.product.Brand;
import com.gyeol.shop.product.BrandRepository;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.function.ToLongFunction;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 브랜드별 월 정산. 반품 신청 기간이 끝나고 처리 중인 반품과 교환이 없으면 확정하고, 확정한 달(한국 시간)에 정산합니다.
 * 확정한 뒤에는 반품할 수 없고 수수료율도 주문할 때 정해지므로, 지난달의 금액은 저장하지 않고 계산해도 바뀌지 않습니다.
 * 매출은 주문한 날로 세므로 같은 달의 브랜드 매출과 금액이 다릅니다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SettlementService {

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    private static final YearMonth FIRST_MONTH = YearMonth.of(2000, 1);
    private static final int PAGE_SIZE = 20;

    /** 수수료는 배송마다 반품을 뺀 판매가로 계산하고 원 아래는 버립니다. */
    private static final String AMOUNTS = """
            select s.id, sum(i.unit_price * i.quantity) sales, sum(i.unit_price * i.returned_quantity) refunded,
                   sum(i.unit_price * (i.quantity - i.returned_quantity)) * s.commission_rate div 100 commission
            """;

    /** 기간 안에 반품 신청 기간이 끝났거나 반품을 처리한 배송만 후보로 찾아서, 전체 주문을 읽지 않습니다. */
    private static final String CONFIRMED = """
            with candidate as (
                select id from shipment
                where delivered_at >= :from - interval :returnDays day and delivered_at < :until - interval :returnDays day
                union
                select i.shipment_id from order_return r join order_item i on i.id = r.order_item_id
                where r.processed_at >= :from and r.processed_at < :until
            ), confirmed as (
                select s.id, greatest(s.delivered_at + interval :returnDays day,
                                      coalesce(max(r.processed_at), s.delivered_at)) confirmed_at
                from candidate c
                  join shipment s on s.id = c.id
                  join order_item i on i.shipment_id = s.id
                  left join order_return r on r.order_item_id = i.id
                where s.status = 'DELIVERED' and (:brandId is null or s.brand_id = :brandId)
                group by s.id
                having confirmed_at >= :from and confirmed_at < :until
                  and count(case when r.status = 'REQUESTED' then 1 end) = 0
            ), amount as (
                %s
                from confirmed c join shipment s on s.id = c.id join order_item i on i.shipment_id = s.id
                group by s.id
            )
            """.formatted(AMOUNTS);

    private final JdbcClient jdbcClient;
    private final BrandRepository brandRepository;

    /** sales - refunded - commission = payout. sales는 쿠폰 할인과 적립금을 빼기 전 판매가 합계입니다. */
    public record Amount(long orderCount, long sales, long refunded, long commission, long payout) {
        static Amount total(List<BrandAmount> brands) {
            return new Amount(sum(brands, Amount::orderCount), sum(brands, Amount::sales),
                    sum(brands, Amount::refunded), sum(brands, Amount::commission), sum(brands, Amount::payout));
        }

        private static long sum(List<BrandAmount> brands, ToLongFunction<Amount> value) {
            return brands.stream().map(BrandAmount::amount).mapToLong(value).sum();
        }
    }

    public record BrandAmount(Long brandId, String brand, Amount amount) {
    }

    /** closed가 false면 아직 끝나지 않은 달이라 금액이 늘 수 있습니다. brands에는 확정한 주문이 있는 브랜드만 있습니다. */
    public record MonthlySettlement(YearMonth month, boolean closed, Amount total, List<BrandAmount> brands) {
    }

    /** commissionRate는 주문할 때의 수수료율(%)입니다. */
    public record Line(Long orderId, Instant confirmedAt, int commissionRate, long sales, long refunded,
                       long commission, long payout) {
    }

    /** commissionRate는 지금 수수료율(%)이고, pending은 달과 상관없이 아직 확정하지 않은 모든 주문입니다. */
    public record BrandSettlement(YearMonth month, boolean closed, String brand, int commissionRate, Amount amount,
                                  Amount pending, PageResponse<Line> lines) {
    }

    private record AmountRow(Long brandId, String brand, long orderCount, long sales, long refunded, long commission) {
        Amount toAmount() {
            return new Amount(orderCount, sales, refunded, commission, sales - refunded - commission);
        }
    }

    private record LineRow(Long orderId, LocalDateTime confirmedAt, int commissionRate, long sales, long refunded,
                           long commission) {
        Line toLine() {
            return new Line(orderId, confirmedAt.toInstant(ZoneOffset.UTC), commissionRate, sales, refunded, commission,
                    sales - refunded - commission);
        }
    }

    /** 정산할 기간. 아직 오지 않은 시각에 확정될 주문은 넣지 않습니다. */
    private record Period(Instant from, Instant until, boolean closed) {
        static Period of(YearMonth month, Instant now) {
            Instant from = startOf(month);
            if (month.isBefore(FIRST_MONTH) || from.isAfter(now)) {
                throw ApiException.badRequest("정산을 볼 수 없는 달입니다.");
            }
            Instant end = startOf(month.plusMonths(1));
            boolean closed = !end.isAfter(now);
            return new Period(from, closed ? end : now, closed);
        }

        private static Instant startOf(YearMonth month) {
            return month.atDay(1).atStartOfDay(KOREA).toInstant();
        }
    }

    public MonthlySettlement month(YearMonth month) {
        Period period = Period.of(month, Instant.now());
        var brands = confirmedAmounts(period, null);
        return new MonthlySettlement(month, period.closed(), Amount.total(brands), brands);
    }

    public BrandSettlement brand(Long brandId, YearMonth month, int page) {
        if (page < 0) {
            throw ApiException.badRequest("페이지 정보가 올바르지 않습니다.");
        }
        Brand brand = brandRepository.findById(brandId)
                .orElseThrow(() -> ApiException.notFound("브랜드를 찾을 수 없습니다."));
        Instant now = Instant.now();
        Period period = Period.of(month, now);
        Amount amount = Amount.total(confirmedAmounts(period, brandId));
        var pageable = PageRequest.of(page, PAGE_SIZE);
        var lines = confirmed("""
                        select s.order_id, c.confirmed_at, s.commission_rate, a.sales, a.refunded, a.commission
                        from amount a join confirmed c on c.id = a.id join shipment s on s.id = a.id
                        order by c.confirmed_at desc, s.id desc limit :size offset :offset""", period, brandId)
                .param("size", PAGE_SIZE).param("offset", pageable.getOffset())
                .query(LineRow.class).stream().map(LineRow::toLine).toList();
        return new BrandSettlement(month, period.closed(), brand.getName(), brand.getCommissionRate(), amount,
                pending(brandId, now), PageResponse.from(new PageImpl<>(lines, pageable, amount.orderCount())));
    }

    private List<BrandAmount> confirmedAmounts(Period period, Long brandId) {
        return confirmed("""
                        select b.id brand_id, b.name brand, count(*) order_count, sum(a.sales) sales,
                               sum(a.refunded) refunded, sum(a.commission) commission
                        from amount a join shipment s on s.id = a.id join brand b on b.id = s.brand_id
                        group by b.id, b.name order by b.name""", period, brandId)
                .query(AmountRow.class).stream()
                .map(r -> new BrandAmount(r.brandId(), r.brand(), r.toAmount())).toList();
    }

    /** brandId가 null이면 모든 브랜드입니다. */
    private JdbcClient.StatementSpec confirmed(String select, Period period, Long brandId) {
        return jdbcClient.sql(CONFIRMED + select)
                .param("from", utc(period.from())).param("until", utc(period.until()))
                .param("returnDays", Shipment.RETURN_PERIOD.toDays()).param("brandId", brandId);
    }

    /** 결제했고, 취소하거나 확정하지 않은 주문. 반품을 신청만 한 상품은 아직 팔린 것으로 셉니다. */
    private Amount pending(Long brandId, Instant now) {
        return jdbcClient.sql("""
                        select null brand_id, null brand, count(*) order_count, coalesce(sum(a.sales), 0) sales,
                               coalesce(sum(a.refunded), 0) refunded, coalesce(sum(a.commission), 0) commission
                        from (
                            %s
                            from shipment s join order_item i on i.shipment_id = s.id
                            where s.brand_id = :brandId and s.status not in ('CANCELED', 'PAYMENT_PENDING', 'PAYMENT_FAILED')
                              and (s.status <> 'DELIVERED' or s.delivered_at >= :now - interval :returnDays day
                                or exists (select 1 from order_item ri join order_return r on r.order_item_id = ri.id
                                           where ri.shipment_id = s.id and r.status = 'REQUESTED'))
                            group by s.id
                        ) a""".formatted(AMOUNTS))
                .param("brandId", brandId).param("now", utc(now)).param("returnDays", Shipment.RETURN_PERIOD.toDays())
                .query(AmountRow.class).single().toAmount();
    }

    /** DB에는 시각을 UTC로 저장합니다. */
    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
