package com.gyeol.shop.cart;

import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.queue.QueueService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/cart")
@RequiredArgsConstructor
public class CartController {

    private final CartService cartService;
    private final QueueService queueService;

    public record AddRequest(
            @NotNull(message = "옵션을 선택해 주세요.") Long optionId,
            @Min(value = 1, message = "수량은 1개 이상이어야 합니다.")
            @Max(value = CartService.MAX_QUANTITY, message = "한 번에 99개까지 담을 수 있습니다.") int quantity) {
    }

    public record QuantityRequest(
            @Min(value = 1, message = "수량은 1개 이상이어야 합니다.")
            @Max(value = CartService.MAX_QUANTITY, message = "수량은 99개까지 가능합니다.") int quantity) {
    }

    public record CartCount(long count) {
    }

    @GetMapping
    public List<CartService.CartLine> list(@AuthenticationPrincipal LoginMember member) {
        return cartService.list(member.getId());
    }

    /** 머리말의 숫자처럼 개수만 필요할 때 씁니다. */
    @GetMapping("/count")
    public CartCount count(@AuthenticationPrincipal LoginMember member) {
        return new CartCount(cartService.count(member.getId()));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public void add(@AuthenticationPrincipal LoginMember member, @Valid @RequestBody AddRequest request) {
        // 재고 행을 잠그기 전에 확인합니다.
        queueService.requirePassForOption(member.getId(), request.optionId());
        cartService.add(member.getId(), request.optionId(), request.quantity());
    }

    @PatchMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeQuantity(@AuthenticationPrincipal LoginMember member, @PathVariable Long id,
                               @Valid @RequestBody QuantityRequest request) {
        cartService.changeQuantity(member.getId(), id, request.quantity());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal LoginMember member, @PathVariable Long id) {
        cartService.remove(member.getId(), id);
    }
}
