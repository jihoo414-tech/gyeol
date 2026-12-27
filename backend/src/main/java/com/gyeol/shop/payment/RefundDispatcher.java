package com.gyeol.shop.payment;

import com.gyeol.shop.payment.RefundService.Claimed;
import com.gyeol.shop.payment.TossClient.Found;
import com.gyeol.shop.payment.TossClient.Rejected;
import com.gyeol.shop.payment.TossClient.Unclear;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 저장된 환불을 토스에 요청합니다. */
@Slf4j
@Component
@RequiredArgsConstructor
class RefundDispatcher {

    private final TossSettings settings;
    private final TossClient toss;
    private final RefundService refunds;

    @Scheduled(fixedDelayString = "${app.payment.poll-interval}")
    void refundDue() {
        if (!settings.enabled) {
            return;
        }
        for (var refund = refunds.claim(); refund.isPresent(); refund = refunds.claim()) {
            refund(refund.get());
        }
    }

    /**
     * 지난번에 응답을 받지 못했어도 토스에서는 환불됐을 수 있으므로, 요청하기 전에 지금까지 취소된 금액을 봅니다.
     * 멱등키만 믿지 않는 까닭은 키가 15일 뒤에 풀리고, 관리자가 다시 시도할 때는 새 키를 쓰기 때문입니다.
     */
    private void refund(Claimed refund) {
        var result = toss.find(refund.paymentKey());
        if (result instanceof Found found) {
            if (found.canceledAmount() >= refund.refundedBefore() + refund.amount()) {
                refunds.markDone(refund);
                return;
            }
            result = toss.cancel(refund.paymentKey(), refund.amount(), refund.reason(), refund.idempotencyKey());
        }
        switch (result) {
            case Found _ -> refunds.markDone(refund);
            // 키 설정은 고치면 되는 문제라 다시 시도합니다.
            case Rejected rejected -> failed(refund, rejected.describe(), rejected.keyProblem());
            case Unclear unclear -> failed(refund, unclear.reason(), true);
        }
    }

    private void failed(Claimed refund, String reason, boolean retryable) {
        log.warn("환불 {}번을 하지 못했습니다. {}번째 시도, {}", refund.id(), refund.attempts(), reason);
        refunds.markFailed(refund, reason, retryable);
    }
}
