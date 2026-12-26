package com.gyeol.shop.cart;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.member.MemberRepository;
import com.gyeol.shop.product.Category;
import com.gyeol.shop.product.LimitedRelease;
import com.gyeol.shop.product.ProductOption;
import com.gyeol.shop.product.ProductOptionRepository;
import com.gyeol.shop.product.ReleaseInfo;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class CartService {

    private final CartItemRepository cartItemRepository;
    private final ProductOptionRepository optionRepository;
    private final MemberRepository memberRepository;

    public record CartLine(Long id, Long productId, String brand, String name, Category category, String colorHex,
                           String imageId, String size, int unitPrice, int quantity, int stock, ReleaseInfo release) {
        static CartLine from(CartItem item) {
            var option = item.getOption();
            var product = option.getProduct();
            return new CartLine(item.getId(), product.getId(), product.getBrand().getName(), product.getName(),
                    product.getCategory(), product.getColorHex(), product.getMainImageId(), option.getSize(),
                    product.getSalePrice(), item.getQuantity(), option.getAvailableStock(),
                    ReleaseInfo.from(product));
        }
    }

    @Transactional(readOnly = true)
    public List<CartLine> list(Long memberId) {
        return cartItemRepository.findByMemberIdOrderByIdDesc(memberId).stream().map(CartLine::from).toList();
    }

    public void add(Long memberId, Long optionId, int quantity) {
        // 옵션 행을 잠가 같은 옵션을 동시에 담을 때 중복 행이 생기지 않게 합니다.
        ProductOption option = optionRepository.findAllForUpdate(List.of(optionId)).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("상품 옵션을 찾을 수 없습니다."));
        var existing = cartItemRepository.findByMemberIdAndOptionId(memberId, optionId);
        int total = quantity + existing.map(CartItem::getQuantity).orElse(0);
        requireStock(option, total);
        requireRelease(option, total);
        existing.ifPresentOrElse(
                item -> item.setQuantity(total),
                () -> cartItemRepository.save(
                        new CartItem(memberRepository.getReferenceById(memberId), option, total)));
    }

    public void changeQuantity(Long memberId, Long itemId, int quantity) {
        CartItem item = find(memberId, itemId);
        requireStock(item.getOption(), quantity);
        // 담은 뒤에 제한이 생겼어도 수량을 줄이는 것은 막지 않습니다.
        if (quantity > item.getQuantity()) {
            requireRelease(item.getOption(), quantity);
        }
        item.setQuantity(quantity);
    }

    public void remove(Long memberId, Long itemId) {
        cartItemRepository.delete(find(memberId, itemId));
    }

    private CartItem find(Long memberId, Long itemId) {
        return cartItemRepository.findByIdAndMemberId(itemId, memberId)
                .orElseThrow(() -> ApiException.notFound("장바구니 상품을 찾을 수 없습니다."));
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
