package com.gyeol.shop.sales;

import com.gyeol.shop.order.OrderSalesChanged;
import com.gyeol.shop.sales.SalesRepository.DailyAmount;
import com.gyeol.shop.sales.SalesRepository.DailyRefund;
import com.gyeol.shop.sales.SalesRepository.ProductAmount;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.List;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 지난 날의 상점 전체 매출 합계를 저장합니다. 주문이 바뀐 날은 낡았다고 표시만 하고, 다음에 매출 현황을 열 때 다시 셉니다.
 * 표시와 저장 모두 sales_day의 그 날 행을 잠그므로, 세는 동안 바뀐 주문이 빠진 채 남지 않습니다.
 */
@Service
@RequiredArgsConstructor
class SalesDayService {

    static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    /** 자정 직전에 받은 주문이 자정이 지나서 저장될 수 있으므로 오늘과 어제는 저장하지 않고 매번 셉니다. */
    private static final int LIVE_DAYS = 2;

    private final SalesRepository salesRepository;
    private final JdbcClient jdbcClient;

    private record StoredDay(int day, long orderCount, long paid, long couponDiscount, long usedPoints,
                             long canceledCount, long canceledPaid, long refunded) {
    }

    record StoredDays(List<DailyAmount> amounts, List<DailyRefund> refunds) {
    }

    /** 이 날부터는 저장한 합계가 없으므로 주문에서 바로 셉니다. */
    static LocalDate firstLiveDay() {
        return LocalDate.now(KOREA).minusDays(LIVE_DAYS - 1);
    }

    static Instant startOf(LocalDate day) {
        return day.atStartOfDay(KOREA).toInstant();
    }

    /** from부터 until 전날까지 저장하지 않았거나 낡은 날 */
    List<LocalDate> findOutdated(LocalDate from, LocalDate until) {
        var fresh = new HashSet<>(jdbcClient
                .sql("select day from sales_day where day >= :from and day < :until and stale = false")
                .param("from", from).param("until", until).query(LocalDate.class).list());
        return from.datesUntil(until).filter(day -> !fresh.contains(day)).toList();
    }

    /** 하루씩 저장해서 그 날의 주문을 바꾸는 요청이 오래 기다리지 않게 합니다. 잠근 다음에 읽은 값이 최신이어야 합니다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    void store(LocalDate day) {
        jdbcClient.sql("insert into sales_day (day) values (:day) on duplicate key update day = :day")
                .param("day", day).update();
        if (!jdbcClient.sql("select stale from sales_day where day = :day").param("day", day)
                .query(Boolean.class).single()) {
            return; // 잠금을 기다리는 동안 다른 요청이 저장했습니다.
        }
        Instant from = startOf(day);
        Instant until = startOf(day.plusDays(1));
        var none = new DailyAmount(0, false, 0, 0, 0, 0);
        var amounts = salesRepository.sumDaily(from, from, until);
        var valid = amounts.stream().filter(a -> !a.canceled()).findFirst().orElse(none);
        var canceled = amounts.stream().filter(DailyAmount::canceled).findFirst().orElse(none);
        long refunded = salesRepository.sumDailyRefunds(from, from, until).stream().mapToLong(DailyRefund::refunded).sum();
        jdbcClient.sql("""
                        update sales_day set stale = false, order_count = :orderCount, paid = :paid,
                            coupon_discount = :couponDiscount, used_points = :usedPoints,
                            canceled_count = :canceledCount, canceled_paid = :canceledPaid, refunded = :refunded
                        where day = :day""")
                .param("orderCount", valid.orderCount()).param("paid", valid.paid())
                .param("couponDiscount", valid.couponDiscount()).param("usedPoints", valid.usedPoints())
                .param("canceledCount", canceled.orderCount()).param("canceledPaid", canceled.paid())
                .param("refunded", refunded).param("day", day).update();

        jdbcClient.sql("delete from sales_day_product where day = :day").param("day", day).update();
        // SalesRepository.sumByProduct와 같은 기준입니다. 상품 수만큼 줄이 생기므로 DB 안에서 바로 옮깁니다.
        jdbcClient.sql("""
                        insert into sales_day_product (day, product_id, sold, returned, amount, delivered)
                        select :day, i.product_id, sum(i.quantity - i.returned_quantity), sum(i.returned_quantity),
                               sum(i.unit_price * (i.quantity - i.returned_quantity)),
                               sum(case when s.status = 'DELIVERED' then i.quantity else 0 end)
                        from orders o join order_item i on i.order_id = o.id join shipment s on s.id = i.shipment_id
                        where o.ordered_at >= :from and o.ordered_at < :until
                          and o.status not in ('CANCELED', 'PAYMENT_PENDING', 'PAYMENT_FAILED')
                        group by i.product_id""")
                .param("day", day).param("from", utc(from)).param("until", utc(until)).update();
    }

    /** 다른 행을 모두 잠근 뒤 마지막에 잠그도록 커밋 직전에 표시합니다. */
    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    void on(OrderSalesChanged event) {
        jdbcClient.sql("insert into sales_day (day) values (:day) on duplicate key update stale = true")
                .param("day", LocalDate.ofInstant(event.orderedAt(), KOREA)).update();
    }

    /** day는 from부터 지난 날 수입니다. */
    StoredDays read(LocalDate from, LocalDate until) {
        var days = jdbcClient.sql("""
                        select datediff(day, :from) day, order_count, paid, coupon_discount, used_points,
                               canceled_count, canceled_paid, refunded
                        from sales_day where day >= :from and day < :until""")
                .param("from", from).param("until", until).query(StoredDay.class).list();
        return new StoredDays(days.stream().flatMap(d -> Stream.of(
                        new DailyAmount(d.day(), false, d.orderCount(), d.paid(), d.couponDiscount(), d.usedPoints()),
                        new DailyAmount(d.day(), true, d.canceledCount(), d.canceledPaid(), 0, 0))).toList(),
                days.stream().map(d -> new DailyRefund(d.day(), d.refunded())).toList());
    }

    List<ProductAmount> readProducts(LocalDate from, LocalDate until) {
        return jdbcClient.sql("""
                        select product_id, sum(sold) sold, sum(returned) returned, sum(amount) amount,
                               sum(delivered) delivered
                        from sales_day_product where day >= :from and day < :until group by product_id""")
                .param("from", from).param("until", until).query(ProductAmount.class).list();
    }

    /** DB에는 시각을 UTC로 저장합니다. */
    private static LocalDateTime utc(Instant instant) {
        return LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }
}
