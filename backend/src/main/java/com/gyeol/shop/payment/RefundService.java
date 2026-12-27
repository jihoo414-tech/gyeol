package com.gyeol.shop.payment;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.common.PageResponse;
import com.gyeol.shop.order.OrderRefunded;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 돌려줄 돈을 저장해 두는 곳입니다. 토스에 요청하는 일은 RefundDispatcher가 합니다. 시각은 모두 DB의 시계로 정합니다. */
@Service
@RequiredArgsConstructor
public class RefundService {

    /** 실패할 때마다 다음 시도까지 기다리는 시간 */
    static final List<Duration> RETRY_DELAYS = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5),
            Duration.ofMinutes(30), Duration.ofHours(2), Duration.ofHours(6));
    static final int MAX_ATTEMPTS = RETRY_DELAYS.size() + 1;
    private static final int PAGE_SIZE = 20;

    private final JdbcClient jdbcClient;

    /** refundedBefore는 같은 결제에서 이미 끝난 환불의 합계, attempts는 이번 시도까지 센 횟수입니다. */
    record Claimed(long id, String paymentKey, long amount, String reason, String idempotencyKey, int attempts,
                   long refundedBefore) {
    }

    public record RefundResponse(long id, Long orderId, long amount, String reason, RefundStatus status, int attempts,
                                 Instant nextAttemptAt, String lastError, Instant createdAt, Instant finishedAt) {
    }

    /** 주문 취소나 반품과 함께 저장되거나 함께 취소됩니다. 모의로 주문한 것은 결제가 없어 아무것도 저장하지 않습니다. */
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void on(OrderRefunded event) {
        jdbcClient.sql("""
                        insert into payment_refund (payment_id, amount, reason, status, idempotency_key, attempts,
                                                    next_attempt_at, created_at)
                        select id, :amount, :reason, 'PENDING', :key, 0, utc_timestamp(6), utc_timestamp(6)
                        from payment where order_id = :orderId and status = 'PAID'""")
                .param("amount", event.amount()).param("reason", event.reason())
                .param("key", UUID.randomUUID().toString()).param("orderId", event.orderId()).update();
    }

    /**
     * 요청할 때가 된 환불 하나를 집습니다. 이미 환불했는지를 토스에 남은 취소 금액으로 확인하므로,
     * 한 결제의 환불은 먼저 생긴 것이 끝난 다음에 집습니다.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    Optional<Claimed> claim() {
        var due = jdbcClient.sql("""
                        select r.id, p.payment_key, r.amount, r.reason, r.idempotency_key, r.attempts + 1 attempts,
                               (select coalesce(sum(d.amount), 0) from payment_refund d
                                where d.payment_id = r.payment_id and d.status = 'DONE') refunded_before
                        from payment_refund r join payment p on p.id = r.payment_id
                        where r.status = 'PENDING' and r.next_attempt_at <= utc_timestamp(6)
                          and not exists (select 1 from payment_refund e
                                          where e.payment_id = r.payment_id and e.status = 'PENDING' and e.id < r.id)
                        order by r.next_attempt_at limit 1 for update of r skip locked""")
                .query(Claimed.class).optional();
        due.ifPresent(refund -> jdbcClient.sql("""
                        update payment_refund set attempts = attempts + 1,
                            next_attempt_at = utc_timestamp(6) + interval :seconds second
                        where id = :id""")
                .param("seconds", PaymentStore.LEASE.toSeconds()).param("id", refund.id()).update());
        return due;
    }

    @Transactional
    void markDone(Claimed refund) {
        jdbcClient.sql("""
                        update payment_refund set status = 'DONE', last_error = null, finished_at = utc_timestamp(6)
                        where id = :id and status = 'PENDING'""")
                .param("id", refund.id()).update();
    }

    /** 다시 시도할 시각을 정합니다. 다시 시도해도 소용없거나 횟수를 다 썼으면 실패로 끝냅니다. */
    @Transactional
    void markFailed(Claimed refund, String error, boolean retryable) {
        boolean retry = retryable && refund.attempts() < MAX_ATTEMPTS;
        jdbcClient.sql("""
                        update payment_refund set status = :status, last_error = :error,
                            next_attempt_at = utc_timestamp(6) + interval :seconds second
                        where id = :id and status = 'PENDING' and attempts = :attempts""")
                .param("status", (retry ? RefundStatus.PENDING : RefundStatus.FAILED).name())
                .param("error", PaymentStore.cut(error))
                .param("seconds", retry ? RETRY_DELAYS.get(refund.attempts() - 1).toSeconds() : 0)
                .param("id", refund.id()).param("attempts", refund.attempts()).update();
    }

    /** status가 null이면 모두 보여 줍니다. */
    @Transactional(readOnly = true)
    public PageResponse<RefundResponse> list(RefundStatus status, int page) {
        if (page < 0) {
            throw ApiException.badRequest("페이지 정보가 올바르지 않습니다.");
        }
        String where = status == null ? "" : " where r.status = :status";
        String name = status == null ? "" : status.name();
        long total = jdbcClient.sql("select count(*) from payment_refund r" + where)
                .param("status", name).query(Long.class).single();
        var items = jdbcClient.sql("select r.*, p.order_id from payment_refund r join payment p on p.id = r.payment_id"
                        + where + " order by r.id desc limit :size offset :offset")
                .param("status", name).param("size", PAGE_SIZE).param("offset", (long) page * PAGE_SIZE)
                .query(RefundService::response).list();
        return new PageResponse<>(items, page, Math.toIntExact((total + PAGE_SIZE - 1) / PAGE_SIZE), total);
    }

    List<RefundResponse> listByOrder(Long orderId) {
        return jdbcClient.sql("""
                        select r.*, p.order_id from payment_refund r join payment p on p.id = r.payment_id
                        where p.order_id = :orderId order by r.id""")
                .param("orderId", orderId).query(RefundService::response).list();
    }

    /**
     * 실패한 환불을 처음부터 다시 시도합니다. 토스는 같은 멱등키에 예전 답을 돌려주므로 키를 바꿉니다.
     * 이미 환불된 것은 요청하기 전에 취소 금액으로 걸러지므로 두 번 환불되지 않습니다.
     */
    @Transactional
    public void retry(Long id) {
        int count = jdbcClient.sql("""
                        update payment_refund set status = 'PENDING', attempts = 0, next_attempt_at = utc_timestamp(6),
                            idempotency_key = :key
                        where id = :id and status = 'FAILED'""")
                .param("key", UUID.randomUUID().toString()).param("id", id).update();
        if (count == 0) {
            throw ApiException.conflict("실패한 환불만 다시 시도할 수 있습니다. 새로고침해 주세요.");
        }
    }

    private static RefundResponse response(ResultSet rs, int row) throws SQLException {
        var status = RefundStatus.valueOf(rs.getString("status"));
        return new RefundResponse(rs.getLong("id"), rs.getLong("order_id"), rs.getLong("amount"),
                rs.getString("reason"), status, rs.getInt("attempts"),
                status == RefundStatus.PENDING ? instant(rs, "next_attempt_at") : null, rs.getString("last_error"),
                instant(rs, "created_at"), instant(rs, "finished_at"));
    }

    /** DB에는 시각을 UTC로 저장합니다. */
    private static Instant instant(ResultSet rs, String column) throws SQLException {
        var time = rs.getObject(column, LocalDateTime.class);
        return time == null ? null : time.toInstant(ZoneOffset.UTC);
    }
}
