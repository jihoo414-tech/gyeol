package com.gyeol.shop.review;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.member.MemberRepository;
import com.gyeol.shop.order.OrderDelivered;
import com.gyeol.shop.order.OrderRepository;
import com.gyeol.shop.order.ProductReturned;
import com.gyeol.shop.point.PointService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 리뷰 적립금을 리뷰와 주문의 지금 상태에 맞춥니다. 이벤트도 주문을 바꾼 트랜잭션 안에서 바로 처리하므로 함께 저장되거나 취소됩니다.
 * 잠근 다음에 읽은 값이 최신이어야 하므로 부르는 쪽은 READ_COMMITTED 트랜잭션이어야 합니다.
 */
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class ReviewRewardService {

    private final ReviewRepository reviewRepository;
    private final OrderRepository orderRepository;
    private final MemberRepository memberRepository;
    private final PointService pointService;

    @EventListener
    public void on(OrderDelivered event) {
        event.productIds().forEach(productId -> sync(event.memberId(), productId));
    }

    @EventListener
    public void on(ProductReturned event) {
        sync(event.memberId(), event.productId());
    }

    /** 리뷰가 있고, 배송이 끝난 상품을 하나라도 반품하지 않고 갖고 있으면 적립을 받습니다. */
    public void sync(Long memberId, Long productId) {
        memberRepository.findForUpdate(memberId)
                .orElseThrow(() -> ApiException.notFound("회원을 찾을 수 없습니다."));
        boolean eligible = reviewRepository.existsByMemberIdAndProductId(memberId, productId)
                && orderRepository.keepsDelivered(memberId, productId);
        pointService.syncReviewReward(memberId, productId, eligible);
    }
}
