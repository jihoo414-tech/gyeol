package com.gyeol.shop.restock;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.member.MemberRepository;
import com.gyeol.shop.product.OptionsReplenished;
import com.gyeol.shop.product.ProductController.ProductSummary;
import com.gyeol.shop.product.ProductOption;
import com.gyeol.shop.product.ProductOptionRepository;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RestockAlertService {

    private final RestockAlertRepository alertRepository;
    private final ProductOptionRepository optionRepository;
    private final MemberRepository memberRepository;

    /** restockedAt이 null이면 아직 기다리는 중입니다. stock은 지금 재고라서 재입고 뒤 다시 품절이면 0입니다. */
    public record AlertResponse(Long optionId, ProductSummary product, String size, int stock,
                                Instant restockedAt, boolean read) {
        static AlertResponse from(RestockAlert a) {
            ProductOption option = a.getOption();
            return new AlertResponse(option.getId(), ProductSummary.from(option.getProduct()), option.getSize(),
                    option.getStock(), a.getRestockedAt(), a.isRead());
        }
    }

    /** 판매를 중지한 상품은 찜 목록처럼 빼고 돌려줍니다. */
    @Transactional(readOnly = true)
    public List<AlertResponse> list(Long memberId) {
        return alertRepository.findAllByMember(memberId).stream().map(AlertResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public long countUnread(Long memberId) {
        return alertRepository.countUnread(memberId);
    }

    /** 옵션 행을 잠그고 재고를 확인합니다. 신청하는 순간 재고가 들어와도 알림이 빠지지 않습니다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void request(Long memberId, Long optionId) {
        ProductOption option = optionRepository.findAllForUpdate(List.of(optionId)).stream().findFirst()
                .filter(o -> o.getProduct().isOnSale())
                .orElseThrow(() -> ApiException.notFound("상품 옵션을 찾을 수 없습니다."));
        if (option.getStock() > 0) {
            throw ApiException.conflict("재고가 들어와 지금 살 수 있는 사이즈입니다.");
        }
        alertRepository.findByMemberIdAndOptionId(memberId, optionId).ifPresentOrElse(RestockAlert::waitAgain,
                () -> alertRepository.save(new RestockAlert(memberRepository.getReferenceById(memberId), option)));
    }

    /** 재고를 바꾼 트랜잭션 안에서 바로 실행되어 함께 저장되거나 취소됩니다. */
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void markRestocked(OptionsReplenished event) {
        alertRepository.markRestocked(event.optionIds(), Instant.now());
    }

    @Transactional
    public void remove(Long memberId, Long optionId) {
        alertRepository.deleteByMemberAndOption(memberId, optionId);
    }

    @Transactional
    public void markRead(Long memberId, Set<Long> optionIds) {
        alertRepository.markRead(memberId, optionIds);
    }
}
