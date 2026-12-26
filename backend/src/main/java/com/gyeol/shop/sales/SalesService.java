package com.gyeol.shop.sales;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.sales.SalesRepository.OrderAmount;
import com.gyeol.shop.sales.SalesRepository.ProductSales;
import com.gyeol.shop.sales.SalesRepository.ReturnCount;
import com.gyeol.shop.sales.SalesRepository.StockLine;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.function.ToLongFunction;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 매출은 주문한 날에 잡습니다. 취소한 주문은 빼고, 완료한 반품의 환불도 환불한 날이 아니라 주문한 날에서 뺍니다.
 * 그래서 지난 기간의 매출도 나중에 반품이 완료되면 줄어들 수 있습니다.
 */
@Service
@RequiredArgsConstructor
public class SalesService {

    private static final ZoneId KOREA = ZoneId.of("Asia/Seoul");
    private static final int MAX_DAYS = 366;
    private static final Limit TOP_PRODUCTS = Limit.of(10);
    private static final Limit STOCK_LINES = Limit.of(20);
    /** 남은 재고가 이 수량 이하면 품절 임박으로 봅니다. */
    private static final int LOW_STOCK = 5;

    private final SalesRepository salesRepository;

    /** productAmount - couponDiscount - usedPoints = paid, paid - refunded = netSales. 취소한 주문은 canceled 값에만 들어갑니다. */
    public record Summary(long productAmount, long couponDiscount, long usedPoints, long paid, long refunded,
                          long netSales, long orderCount, long canceledCount, long canceledAmount) {
        static Summary of(List<OrderAmount> orders) {
            var byCanceled = orders.stream().collect(Collectors.partitioningBy(OrderAmount::canceled));
            var valid = byCanceled.get(false);
            var canceled = byCanceled.get(true);
            long discount = sum(valid, OrderAmount::couponDiscount);
            long points = sum(valid, OrderAmount::usedPoints);
            long paid = sum(valid, OrderAmount::paid);
            long refunded = sum(valid, OrderAmount::refunded);
            return new Summary(paid + discount + points, discount, points, paid, refunded, paid - refunded,
                    valid.size(), canceled.size(), sum(canceled, OrderAmount::paid));
        }
    }

    public record DailySales(LocalDate date, long netSales, long orderCount) {
        static DailySales of(LocalDate date, List<OrderAmount> orders) {
            Summary summary = Summary.of(orders);
            return new DailySales(date, summary.netSales(), summary.orderCount());
        }
    }

    public record SalesReport(LocalDate from, LocalDate to, Summary summary, ReturnCount returns,
                              List<DailySales> daily, List<ProductSales> topProducts) {
    }

    /** total은 목록에 다 담지 못한 옵션까지 센 수입니다. */
    public record StockGroup(long total, List<StockLine> options) {
    }

    public record StockReport(int lowStockLimit, StockGroup low, StockGroup soldOut) {
    }

    /** from과 to는 한국 날짜이고 둘 다 포함합니다. */
    @Transactional(readOnly = true)
    public SalesReport report(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw ApiException.badRequest("시작일은 종료일보다 늦을 수 없습니다.");
        }
        if (from.plusDays(MAX_DAYS).compareTo(to) <= 0) {
            throw ApiException.badRequest("한 번에 %d일까지 볼 수 있습니다.".formatted(MAX_DAYS));
        }
        var start = from.atStartOfDay(KOREA).toInstant();
        var until = to.plusDays(1).atStartOfDay(KOREA).toInstant();
        // DB와 서버의 시간대 설정에 기대지 않도록 날짜는 여기서 나눕니다.
        var orders = salesRepository.findOrderAmounts(start, until);
        var byDate = orders.stream().collect(Collectors.groupingBy(o -> LocalDate.ofInstant(o.orderedAt(), KOREA)));
        var daily = from.datesUntil(to.plusDays(1))
                .map(date -> DailySales.of(date, byDate.getOrDefault(date, List.of()))).toList();
        return new SalesReport(from, to, Summary.of(orders), salesRepository.countReturns(start, until), daily,
                salesRepository.findTopProducts(start, until, TOP_PRODUCTS));
    }

    @Transactional(readOnly = true)
    public StockReport stock() {
        return new StockReport(LOW_STOCK, stockGroup(1, LOW_STOCK), stockGroup(0, 0));
    }

    private StockGroup stockGroup(int min, int max) {
        return new StockGroup(salesRepository.countStock(min, max), salesRepository.findStock(min, max, STOCK_LINES));
    }

    private static long sum(List<OrderAmount> orders, ToLongFunction<OrderAmount> amount) {
        return orders.stream().mapToLong(amount).sum();
    }
}
