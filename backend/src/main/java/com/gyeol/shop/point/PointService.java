package com.gyeol.shop.point;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.common.PageResponse;
import com.gyeol.shop.grade.GradeService;
import com.gyeol.shop.member.Member;
import com.gyeol.shop.member.MemberRepository;
import com.gyeol.shop.order.OrderRepository;
import com.gyeol.shop.product.ProductRepository;
import com.gyeol.shop.review.ReviewRepository;
import java.time.Instant;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 잔액은 회원 행을 잠그고 바꿉니다. 교착을 피하려고 주문, 재고, 회원, 상품 순서로 잠급니다.
 * 잠근 다음에 읽은 값이 최신이어야 하므로 부르는 쪽은 READ_COMMITTED 트랜잭션이어야 합니다.
 */
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class PointService {

    /** 리뷰 하나에 주는 적립금(원) */
    private static final long REVIEW_REWARD = 500;
    private static final int PAGE_SIZE = 20;

    private final PointHistoryRepository historyRepository;
    private final MemberRepository memberRepository;
    private final OrderRepository orderRepository;
    private final ReviewRepository reviewRepository;
    private final ProductRepository productRepository;
    private final GradeService gradeService;

    /** productOnSale은 리뷰를 쓴 상품을 지금도 파는지입니다. 상품이 없는 내역이면 false입니다. */
    public record HistoryResponse(Long id, PointType type, long amount, Long orderId, Long productId,
                                  boolean productOnSale, Instant createdAt) {
        static HistoryResponse from(PointHistory h, Set<Long> onSaleIds) {
            return new HistoryResponse(h.getId(), h.getType(), h.getAmount(), h.getOrderId(), h.getProductId(),
                    h.getProductId() != null && onSaleIds.contains(h.getProductId()), h.getCreatedAt());
        }
    }

    /** rewardPercent는 지금 회원 등급의 적립률입니다. */
    public record PointResponse(long balance, int rewardPercent, long reviewReward, PageResponse<HistoryResponse> history) {
    }

    @Transactional(readOnly = true)
    public PointResponse get(Long memberId, int page) {
        if (page < 0) {
            throw ApiException.badRequest("페이지 정보가 올바르지 않습니다.");
        }
        long balance = memberRepository.findById(memberId).map(Member::getPointBalance)
                .orElseThrow(PointService::memberNotFound);
        var pageable = PageRequest.of(page, PAGE_SIZE, Sort.by(Sort.Direction.DESC, "id"));
        var history = historyRepository.findByMemberId(memberId, pageable);
        var onSaleIds = productRepository.findOnSaleIds(
                history.stream().map(PointHistory::getProductId).filter(Objects::nonNull).toList());
        return new PointResponse(balance, gradeService.gradeOf(memberId).getPointRate(), REVIEW_REWARD,
                PageResponse.from(history.map(h -> HistoryResponse.from(h, onSaleIds))));
    }

    /** 주문할 때의 등급으로 정해 두고 배송이 끝나면 쌓습니다. 원 아래는 버립니다. */
    public long rewardFor(Long memberId, long paidPrice) {
        return paidPrice * gradeService.gradeOf(memberId).getPointRate() / 100;
    }

    /** 0원이면 내역을 남기지 않습니다. */
    public void changeByOrder(Long memberId, PointType type, long amount, Long orderId) {
        if (amount != 0) {
            change(lock(memberId), type, amount, orderId, null);
        }
    }

    /**
     * 리뷰 적립을 지금 상태에 맞춥니다. 리뷰가 있고, 배송이 끝난 상품을 하나라도 반품하지 않고 갖고 있으면
     * 상품마다 한 번 쌓고, 아니면 되돌립니다. 그래서 리뷰를 다시 쓰거나 주문을 취소해도 더 받지 못합니다.
     */
    public void syncReviewReward(Long memberId, Long productId) {
        Member member = lock(memberId);
        long received = historyRepository.reviewPoints(memberId, productId);
        boolean eligible = reviewRepository.existsByMemberIdAndProductId(memberId, productId)
                && orderRepository.keepsDelivered(memberId, productId);
        if (eligible && received == 0) {
            change(member, PointType.REVIEW_REWARD, REVIEW_REWARD, null, productId);
        } else if (!eligible && received > 0) {
            change(member, PointType.REVIEW_REVOKE, -received, null, productId);
        }
    }

    private void change(Member member, PointType type, long amount, Long orderId, Long productId) {
        member.changePoints(amount);
        historyRepository.save(new PointHistory(member, type, amount, orderId, productId));
    }

    private Member lock(Long memberId) {
        return memberRepository.findForUpdate(memberId).orElseThrow(PointService::memberNotFound);
    }

    private static ApiException memberNotFound() {
        return ApiException.notFound("회원을 찾을 수 없습니다.");
    }
}
