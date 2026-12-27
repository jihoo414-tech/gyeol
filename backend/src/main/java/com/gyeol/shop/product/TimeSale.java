package com.gyeol.shop.product;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.time.Duration;
import java.time.Instant;

/**
 * 타임세일. startsAt부터 endsAt 직전까지 평소 할인율 대신 정가에서 discountRate(%)를 뺀 price로 팝니다.
 * 시각이 됐을 때 값을 바꾸는 예약 작업은 없습니다. 가격을 쓸 때마다 시각을 비교하므로 서버가 꺼졌다 켜져도 어긋나지 않습니다.
 */
@Embeddable
public record TimeSale(@Column(name = "time_sale_rate") Integer discountRate,
                       @Column(name = "time_sale_price") Integer price,
                       @Column(name = "time_sale_starts_at") Instant startsAt,
                       @Column(name = "time_sale_ends_at") Instant endsAt) {

    /** JPQL에서 :now에 세일 중인지. 상품의 별칭은 p여야 합니다. 자바에서는 Product.isTimeSaleAt을 씁니다. */
    static final String ACTIVE_AT_NOW = " (p.timeSale.startsAt <= :now and p.timeSale.endsAt > :now) ";

    /** JPQL에서 :now의 판매가. 상품의 별칭은 p여야 합니다. 자바에서는 Product.priceAt을 씁니다. */
    public static final String PRICE_AT_NOW = " (case when" + ACTIVE_AT_NOW
            + "then p.timeSale.price else p.salePrice end) ";

    /** 세일이 끝난 뒤에도, 끝나기 전에 결제창을 연 손님이 그 가격으로 결제를 마칠 수 있는 시간 */
    private static final Duration PAYMENT_GRACE = Duration.ofMinutes(10);

    public boolean isActiveAt(Instant time) {
        return !time.isBefore(startsAt) && !isEndedAt(time);
    }

    public boolean isEndedAt(Instant time) {
        return !time.isBefore(endsAt);
    }

    /** openedAt에 결제창을 열고 now에 결제를 마칠 때 세일 가격을 받을 수 있는지 */
    boolean coversPayment(Instant openedAt, Instant now) {
        return isActiveAt(now) || isActiveAt(openedAt) && now.isBefore(endsAt.plus(PAYMENT_GRACE));
    }
}
