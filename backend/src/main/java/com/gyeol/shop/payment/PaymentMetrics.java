package com.gyeol.shop.payment;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.concurrent.TimeUnit;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 결과를 모르는 결제와 끝나지 않은 환불. MailMetrics처럼 따로 세어 둔 값을 내보냅니다. */
@Component
class PaymentMetrics {

    private final JdbcClient jdbcClient;
    private volatile Backlog backlog = new Backlog(0, 0, 0, 0);

    private record Backlog(long confirming, long oldestSeconds, long refundsPending, long refundsFailed) {
    }

    PaymentMetrics(JdbcClient jdbcClient, MeterRegistry registry) {
        this.jdbcClient = jdbcClient;
        Gauge.builder("gyeol.payment.confirming", () -> backlog.confirming()).register(registry);
        Gauge.builder("gyeol.payment.oldest.confirming", () -> backlog.oldestSeconds()).baseUnit("seconds")
                .register(registry);
        Gauge.builder("gyeol.payment.refunds", () -> backlog.refundsPending()).tag("status", "pending").register(registry);
        Gauge.builder("gyeol.payment.refunds", () -> backlog.refundsFailed()).tag("status", "failed").register(registry);
    }

    @Scheduled(fixedDelay = 30, timeUnit = TimeUnit.SECONDS)
    void refresh() {
        backlog = jdbcClient.sql("""
                select count(*) confirming,
                       coalesce(timestampdiff(second, min(confirming_at), utc_timestamp(6)), 0) oldest_seconds,
                       (select count(*) from payment_refund where status = 'PENDING') refunds_pending,
                       (select count(*) from payment_refund where status = 'FAILED') refunds_failed
                from payment where status = 'CONFIRMING'""").query(Backlog.class).single();
    }
}
