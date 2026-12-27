package com.gyeol.shop.payment;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.order.OrderController.OrderRequest;
import com.gyeol.shop.order.OrderService;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * 결제 상태를 바꾸는 트랜잭션. 토스를 부르는 동안 행을 잠그지 않도록 부르기 전과 부른 뒤를 나눕니다.
 * 결제, 주문 순서로 잠급니다.
 */
@Service
@RequiredArgsConstructor
class PaymentStore {

    /** 이 시간 동안 다른 서버가 같은 결제를 집지 않습니다. 토스를 세 번 부르는 제한 시간보다 길어야 합니다. */
    static final Duration LEASE = Duration.ofMinutes(1);
    /** 결과를 모를 때 다음에 확인할 때까지 기다리는 시간. 돈이 걸려 있어 포기하지 않고 마지막 간격으로 계속 확인합니다. */
    private static final List<Duration> RETRY_DELAYS = List.of(Duration.ofSeconds(5), Duration.ofSeconds(30),
            Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(10));

    private final JdbcClient jdbcClient;
    private final OrderService orderService;
    private final JsonMapper jsonMapper;

    /** 승인을 요청하거나 결과를 확인할 결제. attempts는 이번까지 센 횟수입니다. */
    record Attempt(long id, String orderUid, long amount, String paymentKey, int attempts) {
    }

    /** message는 결제하지 못한 이유입니다. */
    public record PaymentState(PaymentStatus status, Long orderId, String message) {
    }

    private record Row(long id, String orderUid, long amount, PaymentStatus status, String checkout, Long orderId,
                       LocalDateTime createdAt) {
    }

    @Transactional
    String prepare(Long memberId, OrderRequest request) {
        String orderUid = UUID.randomUUID().toString();
        jdbcClient.sql("""
                        insert into payment (order_uid, member_id, amount, status, checkout, attempts, created_at)
                        values (:uid, :memberId, :amount, 'READY', :checkout, 0, utc_timestamp(6))""")
                .param("uid", orderUid).param("memberId", memberId).param("amount", request.expectedPrice())
                .param("checkout", jsonMapper.writeValueAsString(request)).update();
        return orderUid;
    }

    /** 결제창에서 돌아왔을 때 주문할 주문서. 이미 승인을 요청했으면 비어 있습니다. */
    Optional<OrderRequest> findCheckout(Long memberId, String orderUid) {
        return jdbcClient.sql("""
                        select checkout from payment
                        where order_uid = :uid and member_id = :memberId and status = 'READY'""")
                .param("uid", orderUid).param("memberId", memberId).query(String.class).optional()
                .map(json -> jsonMapper.readValue(json, OrderRequest.class));
    }

    /**
     * 승인을 요청하기 전에 주문을 만들어 재고를 잡습니다. 재고가 없으면 여기서 끝나므로 돈이 빠져나가지 않습니다.
     * 이미 승인을 요청한 결제면 비어 있습니다. 그래서 같은 요청이 여러 번 와도 주문은 하나입니다.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    Optional<Attempt> begin(Long memberId, String orderUid, String paymentKey, long amount) {
        Row payment = jdbcClient.sql("""
                        select id, order_uid, amount, status, checkout, order_id, created_at from payment
                        where order_uid = :uid and member_id = :memberId for update""")
                .param("uid", orderUid).param("memberId", memberId).query(Row.class).optional()
                .orElseThrow(PaymentStore::notFound);
        if (payment.status() != PaymentStatus.READY) {
            return Optional.empty();
        }
        // 주소창의 금액을 고쳐도 토스와 우리가 아는 금액이 다르면 승인하지 않습니다.
        if (payment.amount() != amount) {
            throw ApiException.conflict("결제 금액이 주문 금액과 다릅니다.");
        }
        Long orderId = orderService.placePending(memberId, jsonMapper.readValue(payment.checkout(), OrderRequest.class),
                payment.createdAt().toInstant(ZoneOffset.UTC));
        jdbcClient.sql("""
                        update payment set status = 'CONFIRMING', order_id = :orderId, payment_key = :paymentKey,
                            attempts = 1, confirming_at = utc_timestamp(6),
                            next_attempt_at = utc_timestamp(6) + interval :seconds second
                        where id = :id""")
                .param("orderId", orderId).param("paymentKey", paymentKey).param("seconds", LEASE.toSeconds())
                .param("id", payment.id()).update();
        return Optional.of(new Attempt(payment.id(), orderUid, amount, paymentKey, 1));
    }

    /** 결과를 확인할 때가 된 결제 하나를 집습니다. 다른 서버가 집는 중인 행은 건너뜁니다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    Optional<Attempt> claim() {
        var due = jdbcClient.sql("""
                select id, order_uid, amount, payment_key, attempts + 1 attempts from payment
                where status = 'CONFIRMING' and next_attempt_at <= utc_timestamp(6)
                order by next_attempt_at limit 1 for update skip locked""").query(Attempt.class).optional();
        due.ifPresent(attempt -> jdbcClient.sql("""
                        update payment set attempts = attempts + 1,
                            next_attempt_at = utc_timestamp(6) + interval :seconds second
                        where id = :id""")
                .param("seconds", LEASE.toSeconds()).param("id", attempt.id()).update());
        return due;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    void complete(Attempt attempt, String method) {
        lockConfirming(attempt).ifPresent(orderId -> {
            orderService.completePayment(orderId);
            finish(attempt, PaymentStatus.PAID, method, null);
        });
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    void fail(Attempt attempt, String message) {
        lockConfirming(attempt).ifPresent(orderId -> {
            orderService.failPayment(orderId);
            finish(attempt, PaymentStatus.FAILED, null, message);
        });
    }

    /** 결과를 아직 모릅니다. 그사이 다른 서버가 다시 집었으면 횟수가 달라져 아무것도 바꾸지 않습니다. */
    @Transactional
    void postpone(Attempt attempt, String reason) {
        var delay = RETRY_DELAYS.get(Math.min(attempt.attempts(), RETRY_DELAYS.size()) - 1);
        jdbcClient.sql("""
                        update payment set last_error = :reason,
                            next_attempt_at = utc_timestamp(6) + interval :seconds second
                        where id = :id and status = 'CONFIRMING' and attempts = :attempts""")
                .param("reason", cut(reason)).param("seconds", delay.toSeconds())
                .param("id", attempt.id()).param("attempts", attempt.attempts()).update();
    }

    PaymentState state(Long memberId, String orderUid) {
        return jdbcClient.sql("""
                        select status, order_id, if(status = 'FAILED', last_error, null) message from payment
                        where order_uid = :uid and member_id = :memberId""")
                .param("uid", orderUid).param("memberId", memberId).query(PaymentState.class).optional()
                .orElseThrow(PaymentStore::notFound);
    }

    /** 모의로 주문했거나 아직 결제하지 않았으면 null입니다. */
    String findMethod(Long orderId) {
        return jdbcClient.sql("select method from payment where order_id = :orderId").param("orderId", orderId)
                .query((rs, row) -> Optional.ofNullable(rs.getString("method"))).optional()
                .flatMap(method -> method).orElse(null);
    }

    /** 결제창만 열고 그만둔 것은 주소를 오래 갖고 있지 않게 하루 뒤에 지웁니다. 토스의 결제 인증은 그 전에 끝납니다. */
    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.HOURS)
    void deleteAbandoned() {
        jdbcClient.sql("delete from payment where status = 'READY' and created_at < utc_timestamp(6) - interval 1 day")
                .update();
    }

    /** 확인하는 중이던 결제의 주문 번호. 다른 쪽이 먼저 끝냈으면 비어 있습니다. */
    private Optional<Long> lockConfirming(Attempt attempt) {
        return jdbcClient.sql("select order_id from payment where id = :id and status = 'CONFIRMING' for update")
                .param("id", attempt.id()).query(Long.class).optional();
    }

    private void finish(Attempt attempt, PaymentStatus status, String method, String error) {
        jdbcClient.sql("""
                        update payment set status = :status, method = :method, last_error = :error, checkout = null,
                            next_attempt_at = null, finished_at = utc_timestamp(6)
                        where id = :id""")
                .param("status", status.name()).param("method", method).param("error", cut(error))
                .param("id", attempt.id()).update();
    }

    static String cut(String text) {
        return text == null ? null : text.substring(0, Math.min(text.length(), 500));
    }

    private static ApiException notFound() {
        return ApiException.notFound("결제 정보를 찾을 수 없습니다. 장바구니에서 다시 주문해 주세요.");
    }
}
