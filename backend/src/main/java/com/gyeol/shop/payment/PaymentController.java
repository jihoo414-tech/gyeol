package com.gyeol.shop.payment;

import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.order.OrderController.OrderRequest;
import com.gyeol.shop.order.OrderService;
import com.gyeol.shop.payment.PaymentStore.PaymentState;
import com.gyeol.shop.payment.RefundService.RefundResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;
    private final PaymentStore store;
    private final RefundService refundService;
    private final OrderService orderService;
    private final TossSettings settings;

    /** clientKey는 브라우저에 공개해도 되는 키이고, 모의 결제로 주문하는 서버에서는 null입니다. */
    public record ConfigResponse(String clientKey) {
    }

    public record Prepared(String orderUid) {
    }

    public record ConfirmRequest(
            @NotBlank(message = "결제 정보가 올바르지 않습니다.")
            @Size(max = 200, message = "결제 정보가 올바르지 않습니다.") String paymentKey,
            @NotBlank(message = "결제 정보가 올바르지 않습니다.") String orderUid,
            @NotNull(message = "결제 정보가 올바르지 않습니다.") Long amount) {
    }

    public record RefundLine(long amount, String reason, RefundStatus status, Instant finishedAt) {
        static RefundLine from(RefundResponse r) {
            return new RefundLine(r.amount(), r.reason(), r.status(), r.finishedAt());
        }
    }

    @GetMapping("/config")
    public ConfigResponse config() {
        return new ConfigResponse(settings.enabled ? settings.clientKey : null);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Prepared prepare(@AuthenticationPrincipal LoginMember member, @Valid @RequestBody OrderRequest request) {
        return new Prepared(paymentService.prepare(member.getId(), request));
    }

    @PostMapping("/confirm")
    public PaymentState confirm(@AuthenticationPrincipal LoginMember member, @Valid @RequestBody ConfirmRequest request) {
        return paymentService.confirm(member.getId(), request.orderUid(), request.paymentKey(), request.amount());
    }

    @GetMapping("/{orderUid}")
    public PaymentState get(@AuthenticationPrincipal LoginMember member, @PathVariable String orderUid) {
        return store.state(member.getId(), orderUid);
    }

    /** 모의로 주문한 것이면 결제 수단이 null이고 환불도 비어 있습니다. */
    @GetMapping("/orders/{orderId}")
    public OrderPayment ofOrder(@AuthenticationPrincipal LoginMember member, @PathVariable Long orderId) {
        orderService.requireOwner(member.getId(), orderId);
        return new OrderPayment(store.findMethod(orderId),
                refundService.listByOrder(orderId).stream().map(RefundLine::from).toList());
    }

    public record OrderPayment(String method, List<RefundLine> refunds) {
    }
}
