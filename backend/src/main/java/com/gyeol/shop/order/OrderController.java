package com.gyeol.shop.order;

import com.gyeol.shop.cart.CartItemRepository;
import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.queue.QueueService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;
    private final CartItemRepository cartItemRepository;
    private final QueueService queueService;
    private final PaymentRequirement paymentRequirement;

    public record OrderRequest(
            @NotEmpty(message = "주문할 상품을 선택해 주세요.") Set<@NotNull Long> cartItemIds,
            @NotBlank(message = "받는 분을 입력해 주세요.")
            @Size(max = 30, message = "받는 분은 30자 이하로 입력해 주세요.") String receiverName,
            @NotNull(message = "연락처를 입력해 주세요.")
            @Pattern(regexp = "0\\d{1,2}-?\\d{3,4}-?\\d{4}", message = "연락처 형식이 올바르지 않습니다.") String phone,
            @NotBlank(message = "주소를 입력해 주세요.")
            @Size(max = 200, message = "주소는 200자 이하로 입력해 주세요.") String address,
            Long memberCouponId,
            @PositiveOrZero(message = "적립금은 0원 이상이어야 합니다.") Long usedPoints,
            /* 화면에 보여 준 결제 금액 */ Long expectedPrice) {

        long points() {
            return usedPoints == null ? 0 : usedPoints;
        }
    }

    public record OrderCreated(Long id) {
    }

    /**
     * 카드로 결제하는 서버에서는 낼 돈이 없는 주문만 받습니다. 정말 0원인지는 주문하면서 다시 확인합니다.
     * 대기열은 행을 잠그는 주문 트랜잭션 밖에서 확인하고, 주문이 저장된 다음에 자리를 비웁니다.
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderCreated place(@AuthenticationPrincipal LoginMember member, @Valid @RequestBody OrderRequest request) {
        if (paymentRequirement.isRequired() && !Long.valueOf(0).equals(request.expectedPrice())) {
            throw ApiException.conflict("결제가 필요한 주문입니다. 새로고침한 뒤 다시 주문해 주세요.");
        }
        var limitedIds = cartItemRepository.findOpenedLimitedProductIds(
                member.getId(), request.cartItemIds(), Instant.now());
        queueService.requirePass(member.getId(), limitedIds);
        Long orderId = orderService.place(member.getId(), request.cartItemIds(),
                request.receiverName(), request.phone(), request.address(), request.memberCouponId(),
                request.points(), request.expectedPrice());
        queueService.leave(member.getId(), limitedIds);
        return new OrderCreated(orderId);
    }

    @PostMapping("/{id}/cancel")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@AuthenticationPrincipal LoginMember member, @PathVariable Long id) {
        orderService.cancel(member.getId(), id);
    }

    @GetMapping
    public List<OrderService.OrderResponse> list(@AuthenticationPrincipal LoginMember member) {
        return orderService.list(member.getId());
    }

    @GetMapping("/{id}")
    public OrderService.OrderResponse get(@AuthenticationPrincipal LoginMember member, @PathVariable Long id) {
        return orderService.get(member.getId(), id);
    }
}
