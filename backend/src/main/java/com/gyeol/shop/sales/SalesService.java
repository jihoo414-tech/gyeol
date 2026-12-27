package com.gyeol.shop.sales;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.sales.SalesRepository.DailyAmount;
import com.gyeol.shop.sales.SalesRepository.DailyRefund;
import com.gyeol.shop.sales.SalesRepository.ProductAmount;
import com.gyeol.shop.sales.SalesRepository.ProductName;
import com.gyeol.shop.sales.SalesRepository.StockLine;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.function.ToLongFunction;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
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
    private static final int TOP_PRODUCTS = 10;
    private static final Limit STOCK_LINES = Limit.of(20);
    /** 남은 재고가 이 수량 이하면 품절 임박으로 봅니다. */
    private static final int LOW_STOCK = 5;

    private final SalesRepository salesRepository;

    /** productAmount - couponDiscount - usedPoints = paid, paid - refunded = netSales. 취소한 주문은 canceled 값에만 들어갑니다. */
    public record Summary(long productAmount, long couponDiscount, long usedPoints, long paid, long refunded,
                          long netSales, long orderCount, long canceledCount, long canceledAmount) {
        static Summary of(List<DailyAmount> amounts, long refunded) {
            var byCanceled = amounts.stream().collect(Collectors.partitioningBy(DailyAmount::canceled));
            var valid = byCanceled.get(false);
            var canceled = byCanceled.get(true);
            long discount = sum(valid, DailyAmount::couponDiscount);
            long points = sum(valid, DailyAmount::usedPoints);
            long paid = sum(valid, DailyAmount::paid);
            return new Summary(paid + discount + points, discount, points, paid, refunded, paid - refunded,
                    sum(valid, DailyAmount::orderCount), sum(canceled, DailyAmount::orderCount),
                    sum(canceled, DailyAmount::paid));
        }
    }

    public record DailySales(LocalDate date, long netSales, long orderCount) {
        static DailySales of(LocalDate date, List<DailyAmount> amounts, long refunded) {
            Summary summary = Summary.of(amounts, refunded);
            return new DailySales(date, summary.netSales(), summary.orderCount());
        }
    }

    /** returned는 완료한 반품만 세고 교환은 세지 않습니다. */
    public record ReturnCount(long delivered, long returned) {
    }

    /** sold는 반품을 뺀 수량, amount는 그 수량의 판매가 합계(쿠폰 할인과 적립금을 빼기 전)입니다. */
    public record ProductSales(Long productId, String brand, String name, long sold, long returned, long amount) {
    }

    public record SalesReport(LocalDate from, LocalDate to, Summary summary, ReturnCount returns,
                              List<DailySales> daily, List<ProductSales> topProducts) {
    }

    /** total은 목록에 다 담지 못한 옵션까지 센 수입니다. */
    public record StockGroup(long total, List<StockLine> options) {
    }

    public record StockReport(int lowStockLimit, StockGroup low, StockGroup soldOut) {
    }

    /**
     * from과 to는 한국 날짜이고 둘 다 포함합니다. brandId가 null이면 상점 전체의 매출입니다.
     * 브랜드 매출은 쿠폰 할인과 적립금을 빼지 않은 판매가로 셉니다.
     */
    @Transactional(readOnly = true)
    public SalesReport report(LocalDate from, LocalDate to, Long brandId) {
        if (from.isAfter(to)) {
            throw ApiException.badRequest("시작일은 종료일보다 늦을 수 없습니다.");
        }
        if (from.plusDays(MAX_DAYS).compareTo(to) <= 0) {
            throw ApiException.badRequest("한 번에 %d일까지 볼 수 있습니다.".formatted(MAX_DAYS));
        }
        var start = from.atStartOfDay(KOREA).toInstant();
        var until = to.plusDays(1).atStartOfDay(KOREA).toInstant();
        // 한국은 서머타임이 없어 하루가 늘 24시간이므로, DB와 서버의 시간대 설정과 상관없이 지난 날 수로 날짜를 나눕니다.
        var amounts = brandId == null ? salesRepository.sumDaily(start, until)
                : salesRepository.sumDailyByBrand(start, until, brandId);
        var refunds = (brandId == null ? salesRepository.sumDailyRefunds(start, until)
                : salesRepository.sumDailyRefundsByBrand(start, until, brandId)).stream()
                .collect(Collectors.toMap(DailyRefund::day, DailyRefund::refunded));
        var byDay = amounts.stream().collect(Collectors.groupingBy(DailyAmount::day));
        var daily = IntStream.range(0, (int) ChronoUnit.DAYS.between(from, to) + 1)
                .mapToObj(day -> DailySales.of(from.plusDays(day), byDay.getOrDefault(day, List.of()),
                        refunds.getOrDefault(day, 0L)))
                .toList();
        var summary = Summary.of(amounts, refunds.values().stream().mapToLong(Long::longValue).sum());
        var products = salesRepository.sumByProduct(start, until, brandId);
        var returns = new ReturnCount(sum(products, ProductAmount::delivered), sum(products, ProductAmount::returned));
        return new SalesReport(from, to, summary, returns, daily, topProducts(products));
    }

    /** 수량이 같으면 금액이 큰 상품이, 그것도 같으면 나중에 등록한 상품이 앞섭니다. */
    private List<ProductSales> topProducts(List<ProductAmount> products) {
        var top = products.stream().filter(p -> p.sold() > 0)
                .sorted(Comparator.comparingLong(ProductAmount::sold).thenComparingLong(ProductAmount::amount)
                        .thenComparingLong(ProductAmount::productId).reversed())
                .limit(TOP_PRODUCTS).toList();
        var names = salesRepository.findNames(top.stream().map(ProductAmount::productId).toList()).stream()
                .collect(Collectors.toMap(ProductName::id, Function.identity()));
        return top.stream().map(p -> new ProductSales(p.productId(), names.get(p.productId()).brand(),
                names.get(p.productId()).name(), p.sold(), p.returned(), p.amount())).toList();
    }

    /** brandId가 null이면 모든 브랜드의 재고입니다. */
    @Transactional(readOnly = true)
    public StockReport stock(Long brandId) {
        return new StockReport(LOW_STOCK, stockGroup(1, LOW_STOCK, brandId), stockGroup(0, 0, brandId));
    }

    private StockGroup stockGroup(int min, int max, Long brandId) {
        return new StockGroup(salesRepository.countStock(min, max, brandId),
                salesRepository.findStock(min, max, brandId, STOCK_LINES));
    }

    private static <T> long sum(List<T> rows, ToLongFunction<T> value) {
        return rows.stream().mapToLong(value).sum();
    }
}
