package com.gyeol.shop.review;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.common.PageResponse;
import com.gyeol.shop.member.MemberRepository;
import com.gyeol.shop.order.OrderRepository;
import com.gyeol.shop.order.OrderStatus;
import com.gyeol.shop.product.ProductRepository;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class ReviewService {

    private static final int PAGE_SIZE = 10;

    private final ReviewRepository reviewRepository;
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final MemberRepository memberRepository;

    public record ReviewResponse(Long id, int rating, String content, String author, Instant createdAt) {
        static ReviewResponse from(Review r) {
            return new ReviewResponse(r.getId(), r.getRating(), r.getContent(),
                    mask(r.getMember().getName()), r.getCreatedAt());
        }
    }

    public record ProductReviews(Double averageRating, PageResponse<ReviewResponse> reviews) {
    }

    /** review는 아직 쓰지 않았으면 null입니다. */
    public record MyReview(boolean purchased, ReviewResponse review) {
    }

    @Transactional(readOnly = true)
    public ProductReviews list(Long productId, ReviewSort sort, int page) {
        if (page < 0) {
            throw ApiException.badRequest("페이지 정보가 올바르지 않습니다.");
        }
        requireProduct(productId);
        var reviews = reviewRepository.findByProductId(productId, PageRequest.of(page, PAGE_SIZE, sort.getSort()));
        return new ProductReviews(reviewRepository.averageRating(productId),
                PageResponse.from(reviews.map(ReviewResponse::from)));
    }

    @Transactional(readOnly = true)
    public MyReview mine(Long memberId, Long productId) {
        requireProduct(productId);
        return new MyReview(purchased(memberId, productId),
                reviewRepository.findByMemberIdAndProductId(memberId, productId)
                        .map(ReviewResponse::from).orElse(null));
    }

    public Long write(Long memberId, Long productId, int rating, String content) {
        requireProduct(productId);
        if (!purchased(memberId, productId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "구매한 상품에만 리뷰를 쓸 수 있습니다.");
        }
        if (reviewRepository.findByMemberIdAndProductId(memberId, productId).isPresent()) {
            throw duplicate();
        }
        try {
            return reviewRepository.saveAndFlush(new Review(productRepository.getReferenceById(productId),
                    memberRepository.getReferenceById(memberId), rating, content)).getId();
        } catch (DataIntegrityViolationException e) {
            // 등록 버튼을 두 번 눌러 동시에 들어온 경우 유니크 제약이 막아 줍니다.
            throw duplicate();
        }
    }

    public void edit(Long memberId, Long reviewId, int rating, String content) {
        find(memberId, reviewId).edit(rating, content);
    }

    public void delete(Long memberId, Long reviewId) {
        reviewRepository.delete(find(memberId, reviewId));
    }

    private Review find(Long memberId, Long reviewId) {
        return reviewRepository.findByIdAndMemberId(reviewId, memberId)
                .orElseThrow(() -> ApiException.notFound("리뷰를 찾을 수 없습니다."));
    }

    /** 취소한 주문은 구매로 치지 않습니다. 이미 쓴 리뷰는 취소해도 남습니다. */
    private boolean purchased(Long memberId, Long productId) {
        return orderRepository.existsByMemberIdAndStatusNotAndItemsProductId(
                memberId, OrderStatus.CANCELED, productId);
    }

    private void requireProduct(Long productId) {
        if (!productRepository.existsById(productId)) {
            throw ApiException.notFound("상품을 찾을 수 없습니다.");
        }
    }

    private static ApiException duplicate() {
        return ApiException.conflict("이미 이 상품의 리뷰를 썼습니다.");
    }

    /** 누구나 보는 화면이므로 이름은 첫 글자만 남깁니다. */
    private static String mask(String name) {
        int first = name.offsetByCodePoints(0, 1);
        return name.substring(0, first) + "*".repeat(Math.max(1, name.codePointCount(first, name.length())));
    }
}
