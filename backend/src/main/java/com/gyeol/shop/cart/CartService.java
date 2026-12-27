package com.gyeol.shop.cart;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.member.MemberRepository;
import com.gyeol.shop.product.Category;
import com.gyeol.shop.product.LimitedRelease;
import com.gyeol.shop.product.ProductOption;
import com.gyeol.shop.product.ProductOptionRepository;
import com.gyeol.shop.product.ReleaseInfo;
import com.gyeol.shop.product.TimeSaleInfo;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.SortedMap;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class CartService {

    static final int MAX_QUANTITY = 99;

    private final CartItemRepository cartItemRepository;
    private final ProductOptionRepository optionRepository;
    private final MemberRepository memberRepository;

    /** onSale이 false면 판매를 멈춘 상품이라 상품 화면이 없고, stock은 0입니다. */
    public record CartLine(Long id, Long productId, String brand, String name, Category category, String colorHex,
                           String imageId, String size, int unitPrice, int quantity, int stock, boolean onSale,
                           ReleaseInfo release, TimeSaleInfo timeSale) {
        static CartLine from(CartItem item) {
            var option = item.getOption();
            var product = option.getProduct();
            Instant now = Instant.now();
            return new CartLine(item.getId(), product.getId(), product.getBrand().getName(), product.getName(),
                    product.getCategory(), product.getColorHex(), product.getMainImageId(), option.getSize(),
                    product.priceAt(now), item.getQuantity(), option.getAvailableStock(),
                    product.isOnSale(), ReleaseInfo.from(product), TimeSaleInfo.at(product, now));
        }
    }

    @Transactional(readOnly = true)
    public List<CartLine> list(Long memberId) {
        return cartItemRepository.findByMemberIdOrderByIdDesc(memberId).stream().map(CartLine::from).toList();
    }

    /** 수량이 아니라 담은 줄 수입니다. */
    @Transactional(readOnly = true)
    public long count(Long memberId) {
        return cartItemRepository.countByMemberId(memberId);
    }

    /** 주문과 같이 장바구니, 재고 순서로 잠급니다. 잠근 다음에 읽은 값이 최신이도록 READ_COMMITTED로 실행합니다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void add(Long memberId, Long optionId, int quantity) {
        var locked = lockByOption(memberId, optionId);
        // 옵션 행을 잠가 같은 옵션을 동시에 담을 때 중복 행이 생기지 않게 합니다.
        ProductOption option = optionRepository.findAllForUpdate(List.of(optionId)).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("상품 옵션을 찾을 수 없습니다."));
        // 처음에 없던 줄도 옵션을 기다리는 사이 다른 요청이 담았을 수 있습니다.
        var existing = locked.or(() -> lockByOption(memberId, optionId));
        int total = quantity + existing.map(CartItem::getQuantity).orElse(0);
        if (total > MAX_QUANTITY) {
            throw ApiException.conflict("한 사이즈는 %d개까지 담을 수 있습니다.".formatted(MAX_QUANTITY));
        }
        requireStock(option, total);
        requireRelease(option, total);
        existing.ifPresentOrElse(
                item -> item.setQuantity(total),
                () -> cartItemRepository.save(
                        new CartItem(memberRepository.getReferenceById(memberId), option, total)));
    }

    /**
     * 결제하지 못한 상품을 장바구니에 되돌립니다. quantities는 옵션 번호별 수량입니다.
     * 그사이 같은 상품을 또 담았으면 합치고, 재고나 구매 제한은 다시 주문할 때 확인합니다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void putBack(Long memberId, SortedMap<Long, Integer> quantities) {
        // 장바구니, 재고 순서로 잠급니다. 장바구니 줄은 번호 순서로 잠가야 주문과 교착되지 않습니다.
        var itemIds = quantities.keySet().stream()
                .flatMap(id -> cartItemRepository.findIdByOption(memberId, id).stream()).toList();
        if (!itemIds.isEmpty()) {
            cartItemRepository.findAllForUpdate(memberId, itemIds);
        }
        optionRepository.findAllForUpdate(quantities.keySet()).forEach(option -> {
            int quantity = quantities.get(option.getId());
            lockByOption(memberId, option.getId()).ifPresentOrElse(
                    item -> item.setQuantity(Math.min(item.getQuantity() + quantity, MAX_QUANTITY)),
                    () -> cartItemRepository.save(
                            new CartItem(memberRepository.getReferenceById(memberId), option, quantity)));
        });
    }

    /** 담은 뒤에 재고가 줄거나 구매 제한이 생겼어도 수량을 줄이는 것은 막지 않습니다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void changeQuantity(Long memberId, Long itemId, int quantity) {
        CartItem item = cartItemRepository.findForUpdate(itemId, memberId)
                .orElseThrow(() -> ApiException.notFound("장바구니 상품을 찾을 수 없습니다."));
        if (quantity > item.getQuantity()) {
            requireStock(item.getOption(), quantity);
            requireRelease(item.getOption(), quantity);
        }
        item.setQuantity(quantity);
    }

    /** 다른 탭에서 먼저 지웠거나 주문한 상품이면 그대로 성공으로 봅니다. */
    public void remove(Long memberId, Long itemId) {
        cartItemRepository.deleteByIdAndMember(itemId, memberId);
    }

    /** 지울 때와 같은 순서로 잠기도록 번호를 먼저 찾고 그 번호로 잠급니다. 옵션으로 바로 잠그면 교착될 수 있습니다. */
    private Optional<CartItem> lockByOption(Long memberId, Long optionId) {
        return cartItemRepository.findIdByOption(memberId, optionId)
                .flatMap(id -> cartItemRepository.findForUpdate(id, memberId));
    }

    /** 미리 알려 주는 확인입니다. 이미 산 수량까지 합친 제한은 주문할 때 OrderService가 지킵니다. */
    private static void requireRelease(ProductOption option, int quantity) {
        LimitedRelease release = option.getProduct().getRelease();
        if (release == null) {
            return;
        }
        if (!release.isOpenedAt(Instant.now())) {
            throw ApiException.conflict("아직 판매를 시작하지 않은 상품입니다.");
        }
        if (quantity > release.limitPerMember()) {
            throw ApiException.conflict("한 사람당 %d개까지 살 수 있는 상품입니다.".formatted(release.limitPerMember()));
        }
    }

    private static void requireStock(ProductOption option, int quantity) {
        if (option.getAvailableStock() < quantity) {
            throw ApiException.conflict("재고가 부족합니다. 최대 %d개까지 담을 수 있습니다.".formatted(option.getAvailableStock()));
        }
    }
}
