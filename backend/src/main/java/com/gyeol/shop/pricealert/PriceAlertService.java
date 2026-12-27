package com.gyeol.shop.pricealert;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.coupon.MemberPriceService;
import com.gyeol.shop.coupon.MemberPrices;
import com.gyeol.shop.coupon.MemberPrices.BestPrice;
import com.gyeol.shop.mail.MailOutbox;
import com.gyeol.shop.member.MemberRepository;
import com.gyeol.shop.pricealert.PriceAlertRepository.Waiting;
import com.gyeol.shop.product.Product;
import com.gyeol.shop.product.ProductController.ProductSummary;
import com.gyeol.shop.product.ProductOption;
import com.gyeol.shop.product.ProductOptionRepository;
import com.gyeol.shop.product.ProductRepository;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 희망 가격은 상품에 적힌 판매가가 아니라, 그 회원이 쿠폰까지 써서 하나를 살 수 있는 가격과 비교합니다. */
@Service
@RequiredArgsConstructor
public class PriceAlertService {

    private static final DateTimeFormatter KOREAN_TIME = DateTimeFormatter.ofPattern("yyyy년 M월 d일 a h:mm", Locale.KOREAN)
            .withZone(ZoneId.of("Asia/Seoul"));

    private final PriceAlertRepository alertRepository;
    private final ProductRepository productRepository;
    private final ProductOptionRepository optionRepository;
    private final MemberRepository memberRepository;
    private final MemberPriceService priceService;
    private final MailOutbox mailOutbox;

    /** price는 지금 가격입니다. reachedAt과 reachedPrice가 null이면 아직 기다리는 중입니다. */
    public record AlertResponse(Long optionId, ProductSummary product, String size, int stock, int targetPrice,
                                BestPrice price, Instant reachedAt, Long reachedPrice, boolean read) {
        static AlertResponse from(PriceAlert a, MemberPrices prices) {
            ProductOption option = a.getOption();
            Product product = option.getProduct();
            return new AlertResponse(option.getId(), ProductSummary.from(product), option.getSize(), option.getStock(),
                    a.getTargetPrice(), prices.bestPrice(a.getMember().getId(), product.priceAt(Instant.now())),
                    a.getReachedAt(), a.getReachedPrice(), a.isRead());
        }
    }

    /** 판매를 중지한 상품은 찜 목록처럼 빼고 돌려줍니다. */
    @Transactional(readOnly = true)
    public List<AlertResponse> list(Long memberId) {
        var alerts = alertRepository.findAllByMember(memberId);
        if (alerts.isEmpty()) {
            return List.of();
        }
        var prices = priceService.load(List.of(memberId));
        return alerts.stream().map(a -> AlertResponse.from(a, prices)).toList();
    }

    @Transactional(readOnly = true)
    public long countUnread(Long memberId) {
        return alertRepository.countUnread(memberId);
    }

    /** 이 회원이 지금 살 수 있는 가격. 희망 가격을 정할 때 보여 줍니다. */
    @Transactional(readOnly = true)
    public BestPrice price(Long memberId, Long productId) {
        Product product = productRepository.findById(productId).filter(Product::isOnSale)
                .orElseThrow(() -> ApiException.notFound("상품을 찾을 수 없습니다."));
        return priceService.load(List.of(memberId)).bestPrice(memberId, product.priceAt(Instant.now()));
    }

    /** 같은 사이즈에 겹쳐 신청해도 하나만 남도록 옵션 행을 잠급니다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void request(Long memberId, Long optionId, int targetPrice) {
        ProductOption option = optionRepository.findAllForUpdate(List.of(optionId)).stream().findFirst()
                .filter(o -> o.getProduct().isOnSale())
                .orElseThrow(() -> ApiException.notFound("상품 옵션을 찾을 수 없습니다."));
        long price = priceService.load(List.of(memberId))
                .bestPrice(memberId, option.getProduct().priceAt(Instant.now())).price();
        if (targetPrice >= price) {
            throw ApiException.conflict("지금 구매가 %,d원보다 낮게 적어 주세요.".formatted(price));
        }
        alertRepository.findByMemberIdAndOptionId(memberId, optionId).ifPresentOrElse(a -> a.waitFor(targetPrice),
                () -> alertRepository.save(
                        new PriceAlert(memberRepository.getReferenceById(memberId), option, targetPrice)));
    }

    @Transactional
    public void remove(Long memberId, Long optionId) {
        alertRepository.deleteByMemberAndOption(memberId, optionId);
    }

    @Transactional
    public void markRead(Long memberId, Set<Long> optionIds) {
        alertRepository.markRead(memberId, optionIds);
    }

    /** 희망 가격이 됐을 수 있는 회원을 추립니다. 가장 큰 쿠폰을 써도 닿지 않는 신청은 여기서 빠집니다. */
    @Transactional(readOnly = true)
    List<Long> findMembersToCheck() {
        var lowestPrices = priceService.lowestPrices();
        return alertRepository.findCandidates(Instant.now()).stream()
                .filter(c -> lowestPrices.applyAsLong(c.productPrice()) <= c.targetPrice())
                .map(PriceAlertRepository.Candidate::memberId).distinct().sorted().toList();
    }

    /** 회원마다 가격을 계산해 희망 가격이 된 신청을 알림으로 바꾸고, 같은 트랜잭션에서 메일을 저장합니다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    int notifyReached(Collection<Long> memberIds) {
        Instant now = Instant.now();
        var prices = priceService.load(memberIds);
        var mails = new LinkedHashMap<Recipient, List<String>>();
        int count = 0;
        for (Waiting alert : alertRepository.findWaiting(memberIds, now)) {
            BestPrice price = prices.bestPrice(alert.memberId(), alert.productPrice());
            if (price.price() > alert.targetPrice()
                    || alertRepository.markReached(alert.id(), alert.targetPrice(), price.price(), now) == 0) {
                continue;
            }
            count++;
            if (alert.emailVerified()) {
                mails.computeIfAbsent(new Recipient(alert.email(), alert.productId(), alert.productName(),
                        alert.brand(), price, alert.timeSaleEndsAt()), r -> new ArrayList<>()).add(alert.size());
            }
        }
        if (mailOutbox.isEnabled()) {
            // 내용이 같은 메일끼리 모아 한꺼번에 저장합니다.
            mails.entrySet().stream().collect(Collectors.groupingBy(e -> mail(e.getKey(), e.getValue()),
                    LinkedHashMap::new, Collectors.mapping(e -> e.getKey().email(), Collectors.toList())))
                    .forEach((mail, emails) -> mailOutbox.enqueue(emails, mail.subject(), mail.body()));
        }
        return count;
    }

    /** 가격은 사이즈마다 같으므로 한 회원이 같은 상품에 건 알림은 메일 한 통으로 묶습니다. */
    private record Recipient(String email, Long productId, String productName, String brand, BestPrice price,
                             Instant timeSaleEndsAt) {
    }

    private record Mail(String subject, String body) {
    }

    private Mail mail(Recipient to, List<String> sizes) {
        BestPrice price = to.price();
        String coupon = price.couponName() == null ? ""
                : "'%s' 쿠폰을 썼을 때의 가격입니다.%s\n".formatted(price.couponName(), price.received() ? ""
                        : " 아직 받지 않은 쿠폰이니 먼저 받아 주세요.\n" + mailOutbox.link("/coupons"));
        String timeSale = to.timeSaleEndsAt() == null ? ""
                : "타임세일 가격이라 %s까지만 살 수 있습니다.\n".formatted(KOREAN_TIME.format(to.timeSaleEndsAt()));
        return new Mail("[결] %s, 희망 가격이 됐습니다".formatted(to.productName()), """
                지금 %,d원에 살 수 있습니다.
                %s%s
                %s %s
                사이즈: %s
                %s

                한 개만 주문할 때의 가격이고, 쿠폰 수량이나 기간에 따라 바뀔 수 있습니다.
                희망 가격 알림을 신청한 분께 한 번만 보내는 메일입니다.
                """.formatted(price.price(), timeSale, coupon, to.brand(), to.productName(), String.join(", ", sizes),
                mailOutbox.link("/products/" + to.productId())));
    }
}
