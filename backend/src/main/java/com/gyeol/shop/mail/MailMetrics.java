package com.gyeol.shop.mail;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.concurrent.TimeUnit;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 보내지 못한 메일 수와 가장 오래 밀린 시간을 지표로 내보냅니다.
 * 지표를 읽을 때 DB를 조회하면 DB가 멈췄을 때 다른 지표까지 읽지 못하므로, 따로 세어 둔 값을 내보냅니다.
 */
@Component
class MailMetrics {

    private final JdbcClient jdbcClient;
    private volatile Backlog backlog = new Backlog(0, 0, 0);

    private record Backlog(long pending, long failed, long oldestSeconds) {
    }

    MailMetrics(JdbcClient jdbcClient, MeterRegistry registry) {
        this.jdbcClient = jdbcClient;
        Gauge.builder("gyeol.mail.messages", () -> backlog.pending()).tag("status", "pending").register(registry);
        Gauge.builder("gyeol.mail.messages", () -> backlog.failed()).tag("status", "failed").register(registry);
        Gauge.builder("gyeol.mail.oldest.pending", () -> backlog.oldestSeconds()).baseUnit("seconds").register(registry);
    }

    @Scheduled(fixedDelay = 30, timeUnit = TimeUnit.SECONDS)
    void refresh() {
        backlog = jdbcClient.sql("""
                select count(if(status = 'PENDING', 1, null)) pending, count(if(status = 'FAILED', 1, null)) failed,
                       coalesce(timestampdiff(second, min(if(status = 'PENDING', created_at, null)), utc_timestamp(6)), 0)
                           oldest_seconds
                from mail_message where status in ('PENDING', 'FAILED')""").query(Backlog.class).single();
    }
}
