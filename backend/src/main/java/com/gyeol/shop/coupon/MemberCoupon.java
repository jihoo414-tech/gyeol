package com.gyeol.shop.coupon;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.member.Member;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

/** 회원이 받은 쿠폰. 같은 쿠폰은 한 번만 받을 수 있습니다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"member_id", "coupon_id"}))
public class MemberCoupon {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id")
    private Member member;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "coupon_id")
    private Coupon coupon;

    /** 아직 쓰지 않았으면 null입니다. */
    private Instant usedAt;

    MemberCoupon(Member member, Coupon coupon) {
        this.member = member;
        this.coupon = coupon;
    }

    /** 쿠폰을 쓰고 할인 금액을 돌려줍니다. */
    public long use(long orderPrice) {
        if (usedAt != null) {
            throw ApiException.conflict("이미 사용한 쿠폰입니다.");
        }
        if (coupon.isExpired()) {
            throw ApiException.conflict("기간이 끝난 쿠폰입니다.");
        }
        long discount = coupon.discountFor(orderPrice);
        usedAt = Instant.now();
        return discount;
    }

    /** 주문을 취소하면 다시 쓸 수 있습니다. 만료 시각은 늘어나지 않습니다. */
    public void restore() {
        usedAt = null;
    }
}
