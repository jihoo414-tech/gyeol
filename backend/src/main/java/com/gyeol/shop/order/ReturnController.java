package com.gyeol.shop.order;

import com.gyeol.shop.member.LoginMember;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** 신청한 반품과 교환의 상태는 주문 조회(OrderResponse)에 함께 담습니다. */
@RestController
@RequestMapping("/api/orders/{orderId}/returns")
@RequiredArgsConstructor
public class ReturnController {

    private final ReturnService returnService;

    /** exchangeSize를 보내면 같은 상품의 그 사이즈로 바꾸는 교환, 보내지 않으면 반품입니다. */
    public record ReturnRequest(
            @NotNull(message = "상품을 선택해 주세요.") Long orderItemId,
            @NotNull(message = "수량을 선택해 주세요.")
            @Min(value = 1, message = "수량은 1개 이상이어야 합니다.") Integer quantity,
            @NotNull(message = "사유를 선택해 주세요.") ReturnReason reason,
            @Size(max = 500, message = "자세한 내용은 500자 이하로 입력해 주세요.") String detail,
            @Size(min = 1, max = 20, message = "바꿀 사이즈를 선택해 주세요.") String exchangeSize) {
    }

    public record ReturnCreated(Long id) {
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ReturnCreated request(@AuthenticationPrincipal LoginMember member, @PathVariable Long orderId,
                                 @Valid @RequestBody ReturnRequest request) {
        return new ReturnCreated(returnService.request(member.getId(), orderId, request.orderItemId(),
                request.quantity(), request.reason(), request.detail(), request.exchangeSize()));
    }
}
