package com.gyeol.shop.payment;

import com.gyeol.shop.cart.CartItemRepository;
import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.order.OrderController.OrderRequest;
import com.gyeol.shop.order.OrderService;
import com.gyeol.shop.payment.PaymentStore.Attempt;
import com.gyeol.shop.payment.PaymentStore.PaymentState;
import com.gyeol.shop.payment.TossClient.Found;
import com.gyeol.shop.payment.TossClient.Rejected;
import com.gyeol.shop.payment.TossClient.Unclear;
import com.gyeol.shop.queue.QueueService;
import java.time.Instant;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * 결제 순서: 주문서 저장(prepare) → 브라우저가 토스 결제창에서 인증 → 재고를 잡고 승인 요청(confirm).
 * 토스에서 돈이 빠져나가는 때는 인증이 아니라 승인이라서, 재고를 잡지 못하면 승인을 요청하지 않습니다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
class PaymentService {

    /** 토스가 카드로 받는 가장 적은 금액(원) */
    private static final long MIN_AMOUNT = 100;
    private static final String KEY_PROBLEM = "상점의 결제 설정에 문제가 있어 결제하지 못했습니다.";

    private final TossSettings settings;
    private final TossClient toss;
    private final PaymentStore store;
    private final OrderService orderService;
    private final CartItemRepository cartItemRepository;
    private final QueueService queueService;

    /** 결제창을 열기 전에 재고, 쿠폰, 금액, 대기열을 미리 확인합니다. 재고를 잡지는 않습니다. */
    String prepare(Long memberId, OrderRequest request) {
        if (!settings.enabled) {
            throw ApiException.conflict("이 서버는 모의 결제로 주문합니다. 새로고침한 뒤 다시 주문해 주세요.");
        }
        if (request.expectedPrice() == null) {
            throw ApiException.badRequest("결제 금액을 보내 주세요.");
        }
        if (request.expectedPrice() < MIN_AMOUNT) {
            throw ApiException.conflict("카드 결제는 %d원부터 할 수 있습니다. 적립금을 조금 덜 쓰거나 전액 써 주세요.".formatted(MIN_AMOUNT));
        }
        queueService.requirePass(memberId, limitedIds(memberId, request));
        orderService.check(memberId, request);
        return store.prepare(memberId, request);
    }

    /** 결제창에서 돌아온 결제를 승인합니다. 새로고침이나 겹친 요청으로 여러 번 불러도 됩니다. */
    PaymentState confirm(Long memberId, String orderUid, String paymentKey, long amount) {
        // 주문하면 장바구니가 비므로 대기열에서 내보낼 상품을 먼저 찾습니다.
        var limitedIds = store.findCheckout(memberId, orderUid).map(request -> limitedIds(memberId, request))
                .orElse(Set.of());
        // 카드 인증에 몇 분이 걸릴 수 있어 대기열 입장 시간은 결제창을 열 때만 확인합니다. 재고와 구매 제한은 여기서 지킵니다.
        store.begin(memberId, orderUid, paymentKey, amount).ifPresent(attempt -> {
            queueService.leave(memberId, limitedIds);
            try {
                settle(attempt);
            } catch (RuntimeException e) {
                // 이미 승인됐을 수 있으므로 손님에게 실패라고 하지 않습니다. 저장한 것을 보고 settleDue가 이어서 확인합니다.
                log.error("결제 {}번의 결과를 저장하지 못했습니다.", attempt.id(), e);
            }
        });
        return store.state(memberId, orderUid);
    }

    /** 응답을 받지 못했거나 승인하는 중에 서버가 꺼져 결과를 모르는 결제를 확인합니다. */
    @Scheduled(fixedDelayString = "${app.payment.poll-interval}")
    void settleDue() {
        if (!settings.enabled) {
            return;
        }
        for (var attempt = store.claim(); attempt.isPresent(); attempt = store.claim()) {
            settle(attempt.get());
        }
    }

    private void settle(Attempt attempt) {
        boolean first = attempt.attempts() == 1;
        if (!first && settleByStatus(attempt)) {
            return;
        }
        String reason;
        switch (toss.confirm(attempt.paymentKey(), attempt.orderUid(), attempt.amount())) {
            case Found found when found.status() == TossClient.TossStatus.DONE -> {
                store.complete(attempt, found.method());
                return;
            }
            case Found found -> reason = "승인 답의 상태가 " + found.status();
            // 앞서 요청한 승인이 됐을 수도 있으면, 나중에 바뀐 키 때문에 거절된 것을 실패로 여기지 않습니다.
            case Rejected rejected when rejected.keyProblem() && !first -> reason = rejected.describe();
            case Rejected rejected -> {
                store.fail(attempt, rejected.keyProblem() ? KEY_PROBLEM : rejected.message());
                return;
            }
            case Unclear unclear -> reason = unclear.reason();
        }
        if (first && settleByStatus(attempt)) {
            return;
        }
        log.warn("결제 {}번의 승인 결과를 아직 모릅니다. {}번째 확인, {}", attempt.id(), attempt.attempts(), reason);
        store.postpone(attempt, reason);
    }

    /** 토스에 남은 상태로 결과를 정합니다. 아직 정해지지 않았으면 false이고, 승인을 다시 요청해도 됩니다. */
    private boolean settleByStatus(Attempt attempt) {
        if (!(toss.find(attempt.paymentKey()) instanceof Found found)) {
            return false;
        }
        // 이미 끝난 다른 결제의 번호를 보내 공짜로 주문하려는 경우입니다.
        if (!attempt.orderUid().equals(found.orderUid()) || attempt.amount() != found.totalAmount()) {
            store.fail(attempt, "결제 정보가 주문과 다릅니다.");
            return true;
        }
        return switch (found.status()) {
            case DONE -> {
                store.complete(attempt, found.method());
                yield true;
            }
            case CANCELED, ABORTED, EXPIRED -> {
                store.fail(attempt, "결제가 승인되지 않았습니다.");
                yield true;
            }
            case READY, IN_PROGRESS, WAITING_FOR_DEPOSIT, PARTIAL_CANCELED -> false;
        };
    }

    private Set<Long> limitedIds(Long memberId, OrderRequest request) {
        return cartItemRepository.findOpenedLimitedProductIds(memberId, request.cartItemIds(), Instant.now());
    }
}
