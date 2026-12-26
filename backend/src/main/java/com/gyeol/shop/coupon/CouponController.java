package com.gyeol.shop.coupon;

import com.gyeol.shop.member.LoginMember;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/coupons")
@RequiredArgsConstructor
public class CouponController {

    private final CouponService couponService;

    public record CouponIssued(Long id) {
    }

    /** 로그인하지 않아도 볼 수 있습니다. */
    @GetMapping
    public List<CouponService.AvailableCoupon> available(@AuthenticationPrincipal LoginMember member) {
        return couponService.available(member == null ? null : member.getId());
    }

    @GetMapping("/mine")
    public List<CouponService.MyCoupon> mine(@AuthenticationPrincipal LoginMember member) {
        return couponService.mine(member.getId());
    }

    @PostMapping("/{id}/issue")
    @ResponseStatus(HttpStatus.CREATED)
    public CouponIssued issue(@AuthenticationPrincipal LoginMember member, @PathVariable Long id) {
        return new CouponIssued(couponService.issue(member.getId(), id));
    }
}
