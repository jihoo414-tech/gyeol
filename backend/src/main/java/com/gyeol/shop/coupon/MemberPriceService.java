package com.gyeol.shop.coupon;

import com.gyeol.shop.member.GradeReader;
import com.gyeol.shop.member.MemberGrade;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongUnaryOperator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 회원마다 다른 구매가를 계산할 자료를 불러옵니다. 회원이 많아도 쿼리 수가 늘지 않게 한꺼번에 읽습니다. */
@Service
@RequiredArgsConstructor
public class MemberPriceService {

    private final CouponRepository couponRepository;
    private final MemberCouponRepository memberCouponRepository;
    private final GradeReader gradeReader;

    @Transactional(readOnly = true)
    public MemberPrices load(Collection<Long> memberIds) {
        List<Coupon> coupons = couponRepository.findByExpiresAtAfterOrderById(Instant.now());
        var received = new HashMap<Long, Map<Long, Boolean>>();
        if (!coupons.isEmpty()) {
            memberCouponRepository.findReceived(memberIds, coupons.stream().map(Coupon::getId).toList())
                    .forEach(r -> received.computeIfAbsent(r.memberId(), id -> new HashMap<>())
                            .put(r.couponId(), r.used()));
        }
        return new MemberPrices(coupons, received, grades(memberIds, coupons));
    }

    /**
     * 어떤 회원이든 이보다 싸게는 살 수 없는 가격을 구하는 함수입니다. 회원마다 계산하기 전에 가망 없는 것을 거를 때 씁니다.
     * 다 나간 쿠폰도 이미 받은 회원은 쓸 수 있으므로 넣어 계산합니다.
     */
    @Transactional(readOnly = true)
    public LongUnaryOperator lowestPrices() {
        List<Coupon> coupons = couponRepository.findByExpiresAtAfterOrderById(Instant.now());
        return salePrice -> salePrice - coupons.stream().filter(c -> c.isUsableFor(salePrice))
                .mapToLong(c -> c.discountFor(salePrice)).max().orElse(0);
    }

    /** 등급은 주문을 더해 구하므로, 지금 나눠 주는 등급 쿠폰이 있을 때만 계산합니다. */
    private Map<Long, MemberGrade> grades(Collection<Long> memberIds, List<Coupon> coupons) {
        if (coupons.stream().anyMatch(c -> c.getMinGrade() != MemberGrade.BRONZE && !c.isSoldOut())) {
            return gradeReader.gradesOf(memberIds);
        }
        var grades = new HashMap<Long, MemberGrade>();
        memberIds.forEach(id -> grades.put(id, MemberGrade.BRONZE));
        return grades;
    }
}
