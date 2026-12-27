package com.gyeol.shop.pricealert;

import com.gyeol.shop.coupon.MemberPrices.BestPrice;
import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.pricealert.PriceAlertService.AlertResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/price-alerts")
@RequiredArgsConstructor
public class PriceAlertController {

    private final PriceAlertService alertService;

    public record TargetRequest(
            @NotNull(message = "희망 가격을 입력해 주세요.")
            @Min(value = 10, message = "희망 가격은 10원 이상이어야 합니다.") Integer targetPrice) {
    }

    public record UnreadCount(long count) {
    }

    /** 화면에 보여 준 알림만 읽음으로 바꾸도록 옵션을 함께 받습니다. */
    public record ReadRequest(@NotEmpty(message = "읽은 알림을 선택해 주세요.") Set<@NotNull Long> optionIds) {
    }

    @GetMapping
    public List<AlertResponse> list(@AuthenticationPrincipal LoginMember member) {
        return alertService.list(member.getId());
    }

    @GetMapping("/unread-count")
    public UnreadCount unreadCount(@AuthenticationPrincipal LoginMember member) {
        return new UnreadCount(alertService.countUnread(member.getId()));
    }

    @GetMapping("/products/{productId}/price")
    public BestPrice price(@AuthenticationPrincipal LoginMember member, @PathVariable Long productId) {
        return alertService.price(member.getId(), productId);
    }

    @PostMapping("/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(@AuthenticationPrincipal LoginMember member, @Valid @RequestBody ReadRequest request) {
        alertService.markRead(member.getId(), request.optionIds());
    }

    @PutMapping("/{optionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void request(@AuthenticationPrincipal LoginMember member, @PathVariable Long optionId,
                        @Valid @RequestBody TargetRequest request) {
        alertService.request(member.getId(), optionId, request.targetPrice());
    }

    @DeleteMapping("/{optionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@AuthenticationPrincipal LoginMember member, @PathVariable Long optionId) {
        alertService.remove(member.getId(), optionId);
    }
}
