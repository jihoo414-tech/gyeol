package com.gyeol.shop.coupon;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.coupon.CouponService.CouponInfo;
import com.gyeol.shop.member.MemberGrade;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

/** /api/admin 아래는 SecurityConfig에서 관리자만 허용합니다. */
@RestController
@RequestMapping("/api/admin/coupons")
@RequiredArgsConstructor
public class AdminCouponController {

    private static final int MAX_PRICE = 100_000_000;

    private final CouponRepository couponRepository;

    public record AdminCoupon(CouponInfo coupon, int totalQuantity, int issuedQuantity, boolean expired) {
    }

    public record CreateRequest(
            @NotBlank(message = "쿠폰 이름을 입력해 주세요.")
            @Size(max = 50, message = "쿠폰 이름은 50자 이하로 입력해 주세요.") String name,
            @NotNull(message = "할인 방식을 선택해 주세요.") DiscountType discountType,
            @Min(value = 1, message = "할인 값은 1 이상이어야 합니다.")
            @Max(value = MAX_PRICE, message = "할인 값이 너무 큽니다.") int discountValue,
            @Min(value = 0, message = "최소 주문 금액은 0원 이상이어야 합니다.")
            @Max(value = MAX_PRICE, message = "최소 주문 금액이 너무 큽니다.") int minOrderPrice,
            @Min(value = 1, message = "최대 할인 금액은 1원 이상이어야 합니다.") Integer maxDiscountPrice,
            @Min(value = 1, message = "수량은 1장 이상이어야 합니다.")
            @Max(value = 1_000_000, message = "수량은 100만 장까지 가능합니다.") int totalQuantity,
            @NotNull(message = "만료 시각을 입력해 주세요.")
            @Future(message = "만료 시각은 지금보다 뒤여야 합니다.") Instant expiresAt,
            /* 비우면 모든 회원이 받습니다. */ MemberGrade minGrade) {
    }

    public record CouponCreated(Long id) {
    }

    @GetMapping
    public List<AdminCoupon> list() {
        return couponRepository.findAll(Sort.by(Sort.Direction.DESC, "id")).stream()
                .map(c -> new AdminCoupon(CouponInfo.from(c), c.getTotalQuantity(), c.getIssuedQuantity(),
                        c.isExpired()))
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CouponCreated create(@Valid @RequestBody CreateRequest request) {
        boolean percent = request.discountType() == DiscountType.PERCENT;
        if (percent && request.discountValue() > 100) {
            throw ApiException.badRequest("할인율은 100% 이하로 입력해 주세요.");
        }
        return new CouponCreated(couponRepository.save(Coupon.builder().name(request.name().strip())
                .discountType(request.discountType()).discountValue(request.discountValue())
                .minOrderPrice(request.minOrderPrice())
                .maxDiscountPrice(percent ? request.maxDiscountPrice() : null)
                .totalQuantity(request.totalQuantity()).expiresAt(request.expiresAt())
                .minGrade(request.minGrade()).build()).getId());
    }

    /** 더 나눠 주지 않습니다. 이미 받은 쿠폰은 만료될 때까지 쓸 수 있습니다. */
    @PostMapping("/{id}/stop")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void stop(@PathVariable Long id) {
        couponRepository.findForUpdate(id)
                .orElseThrow(() -> ApiException.notFound("쿠폰을 찾을 수 없습니다.")).stopIssuing();
    }
}
