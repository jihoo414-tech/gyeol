package com.gyeol.shop.wish;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.member.MemberRepository;
import com.gyeol.shop.product.Product;
import com.gyeol.shop.product.ProductController.ProductSummary;
import com.gyeol.shop.product.ProductRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class WishService {

    private final WishRepository wishRepository;
    private final ProductRepository productRepository;
    private final MemberRepository memberRepository;

    @Transactional(readOnly = true)
    public List<ProductSummary> list(Long memberId) {
        return wishRepository.findByMemberIdOrderByIdDesc(memberId).stream()
                .filter(wish -> wish.getProduct().isOnSale())
                .map(wish -> ProductSummary.from(wish.getProduct())).toList();
    }

    /** 목록과 같은 상품의 번호만 돌려줍니다. 순서는 정하지 않습니다. */
    @Transactional(readOnly = true)
    public List<Long> productIds(Long memberId) {
        return wishRepository.findOnSaleProductIds(memberId);
    }

    /** 이미 찜한 상품이면 그대로 둡니다. 저장이 실패해도 계속할 수 있게 트랜잭션으로 묶지 않습니다. */
    public void add(Long memberId, Long productId) {
        Product product = productRepository.findById(productId).filter(Product::isOnSale)
                .orElseThrow(() -> ApiException.notFound("상품을 찾을 수 없습니다."));
        if (wishRepository.existsByMemberIdAndProductId(memberId, productId)) {
            return;
        }
        try {
            wishRepository.saveAndFlush(new Wish(memberRepository.getReferenceById(memberId), product));
        } catch (DataIntegrityViolationException e) {
            // 동시에 찜해서 유니크 제약에 걸렸다면 이미 원하는 상태입니다.
            if (!wishRepository.existsByMemberIdAndProductId(memberId, productId)) {
                throw e;
            }
        }
    }

    @Transactional
    public void remove(Long memberId, Long productId) {
        wishRepository.deleteByMemberAndProduct(memberId, productId);
    }
}
