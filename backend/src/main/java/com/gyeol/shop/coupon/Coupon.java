package com.gyeol.shop.coupon;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.member.MemberGrade;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

/** 선착순으로 나눠 주는 쿠폰. 만료 시각이 지나면 받을 수도 쓸 수도 없습니다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Coupon {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 50)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DiscountType discountType;

    /** 정액이면 원, 정률이면 % */
    @Column(nullable = false)
    private int discountValue;

    @Column(nullable = false)
    private int minOrderPrice;

    /** 정률 할인의 상한(원). 상한이 없으면 null입니다. */
    private Integer maxDiscountPrice;

    @Column(nullable = false)
    private int totalQuantity;

    @Column(nullable = false)
    private int issuedQuantity;

    @Column(nullable = false)
    private Instant expiresAt;

    /** 이 등급 이상만 받을 수 있습니다. 브론즈면 모든 회원이 받습니다. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MemberGrade minGrade;

    @Builder
    private Coupon(String name, DiscountType discountType, int discountValue, int minOrderPrice,
                   Integer maxDiscountPrice, int totalQuantity, Instant expiresAt, MemberGrade minGrade) {
        this.name = name;
        this.discountType = discountType;
        this.discountValue = discountValue;
        this.minOrderPrice = minOrderPrice;
        this.maxDiscountPrice = maxDiscountPrice;
        this.totalQuantity = totalQuantity;
        this.expiresAt = expiresAt;
        this.minGrade = minGrade == null ? MemberGrade.BRONZE : minGrade;
    }

    public boolean isExpired() {
        return !Instant.now().isBefore(expiresAt);
    }

    public boolean isSoldOut() {
        return issuedQuantity >= totalQuantity;
    }

    void issue() {
        if (isExpired()) {
            throw ApiException.conflict("기간이 끝난 쿠폰입니다.");
        }
        if (isSoldOut()) {
            throw ApiException.conflict("쿠폰이 모두 소진되었습니다.");
        }
        issuedQuantity++;
    }

    /** 남은 수량을 없애 더 나눠 주지 않습니다. */
    void stopIssuing() {
        totalQuantity = issuedQuantity;
    }

    boolean isUsableFor(long orderPrice) {
        return orderPrice >= minOrderPrice;
    }

    /** 할인 금액(원). 정률은 10원 미만을 버리고, 주문 금액보다 많이 깎지 않습니다. */
    long discountFor(long orderPrice) {
        if (!isUsableFor(orderPrice)) {
            throw ApiException.conflict("%,d원 이상 주문할 때 쓸 수 있는 쿠폰입니다.".formatted(minOrderPrice));
        }
        long discount = discountType == DiscountType.FIXED
                ? discountValue : orderPrice * discountValue / 100 / 10 * 10;
        if (maxDiscountPrice != null) {
            discount = Math.min(discount, maxDiscountPrice);
        }
        return Math.min(discount, orderPrice);
    }
}
