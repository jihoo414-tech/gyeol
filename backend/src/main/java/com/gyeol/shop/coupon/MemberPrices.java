package com.gyeol.shop.coupon;

import com.gyeol.shop.member.MemberGrade;
import java.util.List;
import java.util.Map;

/**
 * 회원이 쿠폰까지 써서 상품 하나를 살 수 있는 가장 낮은 가격을 계산합니다. 할인은 주문과 같은 Coupon.discountFor로 구합니다.
 * 이미 받은 쿠폰과, 아직 받지 않았지만 지금 받을 수 있는 쿠폰 가운데 가장 많이 깎는 하나를 씁니다.
 */
public class MemberPrices {

    /** couponName이 null이면 쓸 수 있는 쿠폰이 없다는 뜻입니다. received가 false면 쿠폰부터 받아야 합니다. */
    public record BestPrice(long price, String couponName, boolean received) {
    }

    private final List<Coupon> coupons;
    /** 회원마다 받은 쿠폰 번호와 썼는지 여부 */
    private final Map<Long, Map<Long, Boolean>> received;
    private final Map<Long, MemberGrade> grades;

    MemberPrices(List<Coupon> coupons, Map<Long, Map<Long, Boolean>> received, Map<Long, MemberGrade> grades) {
        this.coupons = coupons;
        this.received = received;
        this.grades = grades;
    }

    /** 불러올 때 넘긴 회원만 계산할 수 있습니다. */
    public BestPrice bestPrice(Long memberId, long salePrice) {
        var mine = received.getOrDefault(memberId, Map.of());
        var best = new BestPrice(salePrice, null, true);
        for (Coupon coupon : coupons) {
            Boolean used = mine.get(coupon.getId());
            boolean usable = used != null ? !used
                    : !coupon.isSoldOut() && grades.get(memberId).isAtLeast(coupon.getMinGrade());
            if (!usable || !coupon.isUsableFor(salePrice)) {
                continue;
            }
            long price = salePrice - coupon.discountFor(salePrice);
            // 가격이 같으면 새로 받지 않아도 되는 쿠폰을 고릅니다.
            if (price < best.price() || price == best.price() && !best.received() && used != null) {
                best = new BestPrice(price, coupon.getName(), used != null);
            }
        }
        return best;
    }
}
