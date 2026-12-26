package com.gyeol.shop.coupon;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.grade.GradeService;
import com.gyeol.shop.grade.MemberGrade;
import com.gyeol.shop.member.MemberRepository;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CouponService {

    private final CouponRepository couponRepository;
    private final MemberCouponRepository memberCouponRepository;
    private final MemberRepository memberRepository;
    private final GradeService gradeService;

    public record CouponInfo(Long id, String name, DiscountType discountType, int discountValue,
                             int minOrderPrice, Integer maxDiscountPrice, Instant expiresAt,
                             MemberGrade minGrade, String minGradeLabel) {
        static CouponInfo from(Coupon c) {
            return new CouponInfo(c.getId(), c.getName(), c.getDiscountType(), c.getDiscountValue(),
                    c.getMinOrderPrice(), c.getMaxDiscountPrice(), c.getExpiresAt(),
                    c.getMinGrade(), c.getMinGrade().getLabel());
        }
    }

    /** locked는 회원의 등급이 낮아 받을 수 없다는 뜻입니다. 비로그인이면 등급을 모르므로 false입니다. */
    public record AvailableCoupon(CouponInfo coupon, boolean soldOut, boolean received, boolean locked) {
    }

    /** id는 쿠폰이 아니라 회원이 받은 쿠폰의 번호입니다. 주문할 때 이 값을 보냅니다. */
    public record MyCoupon(Long id, CouponInfo coupon, boolean used, boolean expired) {
    }

    /** 비로그인이면 memberId가 null입니다. */
    @Transactional(readOnly = true)
    public List<AvailableCoupon> available(Long memberId) {
        Set<Long> received = memberId == null ? Set.of()
                : memberCouponRepository.findByMemberIdOrderByIdDesc(memberId).stream()
                        .map(m -> m.getCoupon().getId()).collect(Collectors.toSet());
        MemberGrade grade = memberId == null ? null : gradeService.gradeOf(memberId);
        return couponRepository.findByExpiresAtAfterOrderById(Instant.now()).stream()
                .map(c -> new AvailableCoupon(CouponInfo.from(c), c.isSoldOut(), received.contains(c.getId()),
                        grade != null && !grade.isAtLeast(c.getMinGrade())))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MyCoupon> mine(Long memberId) {
        return memberCouponRepository.findByMemberIdOrderByIdDesc(memberId).stream()
                .map(m -> new MyCoupon(m.getId(), CouponInfo.from(m.getCoupon()),
                        m.getUsedAt() != null, m.getCoupon().isExpired()))
                .toList();
    }

    /**
     * 쿠폰 행을 잠근 뒤 확인하므로 동시에 눌러도 수량을 넘기거나 두 장을 받지 않습니다.
     * 등급은 받을 때만 확인합니다. 받은 뒤 등급이 내려가도 그 쿠폰은 쓸 수 있습니다.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Long issue(Long memberId, Long couponId) {
        Coupon coupon = couponRepository.findForUpdate(couponId)
                .orElseThrow(() -> ApiException.notFound("쿠폰을 찾을 수 없습니다."));
        if (memberCouponRepository.existsByMemberIdAndCouponId(memberId, couponId)) {
            throw ApiException.conflict("이미 받은 쿠폰입니다.");
        }
        if (!gradeService.gradeOf(memberId).isAtLeast(coupon.getMinGrade())) {
            throw ApiException.conflict("%s 등급부터 받을 수 있는 쿠폰입니다.".formatted(coupon.getMinGrade().getLabel()));
        }
        coupon.issue();
        return memberCouponRepository.save(
                new MemberCoupon(memberRepository.getReferenceById(memberId), coupon)).getId();
    }
}
