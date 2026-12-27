package com.gyeol.shop.monitoring;

import com.gyeol.shop.order.OrderPlaced;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** 서버는 정상인데 주문만 끊긴 상황을 알 수 있도록 주문 수와 결제 금액을 셉니다. */
@Component
class OrderMetrics {

    private final DistributionSummary paidPrice;

    OrderMetrics(MeterRegistry registry) {
        paidPrice = DistributionSummary.builder("gyeol.orders.paid").baseUnit("won")
                .description("주문 수와 결제 금액").register(registry);
    }

    /** 저장이 취소된 주문을 세지 않도록 커밋된 뒤에 셉니다. */
    @TransactionalEventListener
    void count(OrderPlaced event) {
        paidPrice.record(event.paidPrice());
    }
}
