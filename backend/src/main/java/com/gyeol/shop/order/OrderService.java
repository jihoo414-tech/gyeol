package com.gyeol.shop.order;

import com.gyeol.shop.cart.CartItem;
import com.gyeol.shop.cart.CartItemRepository;
import com.gyeol.shop.cart.CartService;
import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.common.PageResponse;
import com.gyeol.shop.coupon.MemberCouponRepository;
import com.gyeol.shop.member.Member;
import com.gyeol.shop.member.MemberRepository;
import com.gyeol.shop.point.PointService;
import com.gyeol.shop.point.PointType;
import com.gyeol.shop.product.Category;
import com.gyeol.shop.product.LimitedRelease;
import com.gyeol.shop.product.Product;
import com.gyeol.shop.product.ProductOption;
import com.gyeol.shop.product.ProductOptionRepository;
import com.gyeol.shop.product.ProductRepository;
import com.gyeol.shop.product.StockService;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

@Service
@RequiredArgsConstructor
public class OrderService {

    private static final int ADMIN_PAGE_SIZE = 20;

    private final OrderRepository orderRepository;
    private final ShipmentRepository shipmentRepository;
    private final CartItemRepository cartItemRepository;
    private final ProductOptionRepository optionRepository;
    private final ProductRepository productRepository;
    private final StockService stockService;
    private final CartService cartService;
    private final MemberRepository memberRepository;
    private final MemberCouponRepository memberCouponRepository;
    private final PointService pointService;
    private final ApplicationEventPublisher events;

    /** returnableQuantity는 지금 반품이나 교환을 신청할 수 있는 수량이고, onSale은 상품을 지금도 파는지입니다. */
    public record OrderLine(Long id, Long productId, String brand, String name, Category category,
                            String colorHex, String imageId, String size, int unitPrice, int quantity, boolean onSale,
                            int returnableQuantity, List<ReturnService.ReturnResponse> returns) {
        static OrderLine from(OrderItem i, Set<Long> onSaleIds) {
            return new OrderLine(i.getId(), i.getProductId(), i.getBrandName(),
                    i.getProductName(), i.getCategory(), i.getColorHex(), i.getImageId(), i.getSize(), i.getUnitPrice(),
                    i.getQuantity(), onSaleIds.contains(i.getProductId()),
                    i.getShipment().isReturnable() ? i.getUnreturnedQuantity() : 0,
                    i.getReturns().stream().map(ReturnService.ReturnResponse::from).toList());
        }
    }

    /**
     * platformShipping이 true면 여러 브랜드의 상품을 플랫폼이 모아서 한 번에 보냅니다.
     * rewardPoints는 배송이 끝나면 쌓이는 적립금입니다.
     */
    public record OrderResponse(Long id, OrderStatus status, String receiverName, String phone, String address,
                                long totalPrice, long discountPrice, String couponName, long usedPoints,
                                long rewardPoints, Instant orderedAt, boolean cancelable,
                                Instant returnableUntil, boolean platformShipping, List<OrderLine> items) {
        static OrderResponse from(Order o, Set<Long> onSaleIds) {
            return new OrderResponse(o.getId(), o.getStatus(), o.getReceiverName(), o.getPhone(), o.getAddress(),
                    o.getTotalPrice(), o.getDiscountPrice(), o.getCouponName(), o.getUsedPoints(), o.getRewardPoints(),
                    o.getOrderedAt(), o.canCancel(), o.getReturnableUntil(), o.isPlatformShipping(),
                    o.getItems().stream().map(i -> OrderLine.from(i, onSaleIds)).toList());
        }
    }

    /**
     * 브랜드 담당자가 보는 주문. 다른 브랜드의 상품과 결제 금액은 넣지 않습니다. productAmount는 할인을 나누기 전 판매가 합계입니다.
     * 플랫폼이 보내는 주문은 브랜드가 배송지를 알 필요가 없으므로 받는 분, 연락처, 주소가 null입니다.
     */
    public record BrandShipment(Long id, Long orderId, OrderStatus status, boolean platformShipping,
                                String receiverName, String phone, String address, Instant orderedAt,
                                long productAmount, List<ShippedItem> items) {
        static BrandShipment from(Shipment s) {
            Order o = s.getOrder();
            boolean platform = o.isPlatformShipping();
            return new BrandShipment(s.getId(), o.getId(), s.getStatus(), platform,
                    platform ? null : o.getReceiverName(), platform ? null : o.getPhone(),
                    platform ? null : o.getAddress(), o.getOrderedAt(),
                    s.getItems().stream().mapToLong(OrderItem::getLinePrice).sum(),
                    s.getItems().stream().map(i -> new ShippedItem(i.getProductName(), i.getSize(), i.getQuantity()))
                            .toList());
        }
    }

    public record ShippedItem(String name, String size, int quantity) {
    }

    /** 장바구니 상품을 주문합니다. 재고 차감, 쿠폰과 적립금 사용, 주문 저장, 장바구니 비우기가 한 트랜잭션입니다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Long place(Long memberId, Set<Long> cartItemIds, String receiverName, String phone, String address,
                      Long memberCouponId, long usedPoints, Long expectedPrice) {
        Order order = create(OrderStatus.PAID, memberId, cartItemIds, receiverName, phone, address, memberCouponId,
                usedPoints, expectedPrice, null);
        events.publishEvent(new OrderPlaced(order.getId(), order.getTotalPrice()));
        return order.getId();
    }

    /**
     * 결제 승인을 받기 전에 재고, 쿠폰, 적립금을 먼저 잡아 둡니다. 승인 결과는 completePayment나 failPayment로 알립니다.
     * openedAt은 결제창을 연 시각입니다. 결제하는 사이 타임세일이 끝났어도 잠시는 결제창에서 본 가격을 지킵니다.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Long placePending(Long memberId, OrderController.OrderRequest request, Instant openedAt) {
        return create(OrderStatus.PAYMENT_PENDING, memberId, request.cartItemIds(), request.receiverName(),
                request.phone(), request.address(), request.memberCouponId(), request.points(),
                request.expectedPrice(), openedAt).getId();
    }

    /** 지금 주문할 수 있는지 끝까지 해 보고 모두 되돌립니다. 결제창을 열기 전에 안 되는 이유를 알려 줄 때 씁니다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void check(Long memberId, OrderController.OrderRequest request) {
        placePending(memberId, request, null);
        TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void completePayment(Long orderId) {
        Order order = orderRepository.findForUpdate(orderId).orElseThrow(OrderService::notFound);
        order.completePayment();
        // 저장해 둔 매출 합계는 그저께까지라서 늦게 확인된 결제만 다시 세면 됩니다. 주문마다 알리면 같은 날짜 행을 서로 기다립니다.
        if (order.getOrderedAt().isBefore(Instant.now().minus(Duration.ofDays(1)))) {
            events.publishEvent(new OrderSalesChanged(order.getOrderedAt()));
        }
        events.publishEvent(new OrderPlaced(orderId, order.getTotalPrice()));
    }

    /** 결제하지 못한 주문이 잡아 둔 것을 모두 되돌리고, 다시 주문할 수 있게 장바구니도 채웁니다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void failPayment(Long orderId) {
        Order order = orderRepository.findForUpdate(orderId).orElseThrow(OrderService::notFound);
        order.failPayment();
        var quantities = optionQuantities(order);
        cartService.putBack(order.getMember().getId(), quantities);
        release(order, quantities);
    }

    /** openedAt은 결제창을 거치지 않은 주문이면 null입니다. */
    private Order create(OrderStatus status, Long memberId, Set<Long> cartItemIds, String receiverName, String phone,
                         String address, Long memberCouponId, long usedPoints, Long expectedPrice,
                         Instant openedAt) {
        List<CartItem> cartItems = cartItemRepository.findAllForUpdate(memberId, cartItemIds);
        if (cartItems.size() != cartItemIds.size()) {
            throw ApiException.conflict("장바구니가 변경되었습니다. 다시 확인해 주세요.");
        }

        var quantities = cartItems.stream()
                .collect(Collectors.toMap(c -> c.getOption().getId(), CartItem::getQuantity));
        var options = optionRepository.findAllForUpdate(quantities.keySet()).stream()
                .collect(Collectors.toMap(ProductOption::getId, Function.identity(), (a, b) -> a, TreeMap::new));

        Order order = new Order(memberRepository.getReferenceById(memberId), status,
                receiverName.strip(), phone.strip(), address.strip());
        var soldByProduct = new TreeMap<Long, Integer>();
        options.forEach((id, option) -> {
            int quantity = quantities.get(id);
            option.decreaseStock(quantity);
            Product product = option.getProduct();
            Instant now = order.getOrderedAt();
            order.addItem(option, openedAt == null ? product.priceAt(now) : product.priceForPayment(openedAt, now), quantity);
            soldByProduct.merge(product.getId(), quantity, Integer::sum);
        });
        if (memberCouponId != null) {
            order.applyCoupon(memberCouponRepository.findForUpdate(memberCouponId, memberId)
                    .orElseThrow(() -> ApiException.notFound("쿠폰을 찾을 수 없습니다.")));
        }
        Member member = memberRepository.findForUpdate(memberId)
                .orElseThrow(() -> ApiException.notFound("회원을 찾을 수 없습니다."));
        // 사이즈가 다르면 재고 행도 달라서, 회원 행을 잠근 다음에 세야 같은 회원의 동시 주문이 제한을 넘지 않습니다.
        options.values().stream().map(ProductOption::getProduct).distinct().forEach(product ->
                requireRelease(memberId, product, soldByProduct.get(product.getId()), order.getOrderedAt()));
        order.usePoints(usedPoints, member.getPointBalance());
        order.setRewardPoints(pointService.rewardFor(memberId, order.getTotalPrice()));
        // 장바구니를 보는 사이 가격이 바뀌었다면 모르는 금액으로 결제하지 않게 막습니다.
        if (expectedPrice != null && expectedPrice != order.getTotalPrice()) {
            throw ApiException.conflict("상품 가격이 바뀌었습니다. 금액을 확인하고 다시 주문해 주세요.");
        }
        orderRepository.save(order);
        pointService.changeByOrder(memberId, PointType.ORDER_USE, -usedPoints, order.getId());
        cartItemRepository.deleteAll(cartItems);
        soldByProduct.forEach(productRepository::changeSalesCount);
        return order;
    }

    private void requireRelease(Long memberId, Product product, int quantity, Instant orderedAt) {
        LimitedRelease release = product.getRelease();
        if (release == null) {
            return;
        }
        if (!release.isOpenedAt(orderedAt)) {
            throw ApiException.conflict("아직 판매를 시작하지 않은 상품입니다: " + product.getName());
        }
        long bought = orderRepository.countBought(memberId, product.getId(), release.opensAt());
        if (bought + quantity > release.limitPerMember()) {
            throw ApiException.conflict("한 사람당 %d개까지 살 수 있는 상품입니다: %s. 이미 산 수량: %d개"
                    .formatted(release.limitPerMember(), product.getName(), bought));
        }
    }

    /** 재고, 쿠폰, 적립금, 판매량을 한 트랜잭션에서 되돌립니다. 잠그는 순서는 주문할 때와 같습니다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void cancel(Long memberId, Long orderId) {
        Order order = orderRepository.findForUpdate(orderId, memberId).orElseThrow(OrderService::notFound);
        order.cancel();
        release(order, optionQuantities(order));
        events.publishEvent(new OrderSalesChanged(order.getOrderedAt()));
        if (order.getTotalPrice() > 0) {
            events.publishEvent(new OrderRefunded(orderId, order.getTotalPrice(), "주문 취소"));
        }
    }

    /** 옵션 번호별 주문 수량. 주문 뒤에 없어진 옵션은 되돌릴 재고가 없으므로 넘어갑니다. */
    private TreeMap<Long, Integer> optionQuantities(Order order) {
        var quantities = new TreeMap<Long, Integer>();
        for (OrderItem item : order.getItems()) {
            optionRepository.findIdByProductAndSize(item.getProductId(), item.getSize())
                    .ifPresent(id -> quantities.put(id, item.getQuantity()));
        }
        return quantities;
    }

    private void release(Order order, Map<Long, Integer> quantities) {
        var soldByProduct = new TreeMap<Long, Integer>();
        order.getItems().forEach(i -> soldByProduct.merge(i.getProductId(), i.getQuantity(), Integer::sum));
        stockService.restore(quantities);
        pointService.changeByOrder(order.getMember().getId(), PointType.ORDER_REFUND, order.getUsedPoints(), order.getId());
        soldByProduct.forEach((id, quantity) -> productRepository.changeSalesCount(id, -quantity));
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> list(Long memberId) {
        return toResponses(orderRepository.findByMemberIdOrderByIdDesc(memberId));
    }

    @Transactional(readOnly = true)
    public OrderResponse get(Long memberId, Long orderId) {
        Order order = orderRepository.findByIdAndMemberId(orderId, memberId).orElseThrow(OrderService::notFound);
        return toResponses(List.of(order)).getFirst();
    }

    @Transactional(readOnly = true)
    public void requireOwner(Long memberId, Long orderId) {
        if (!orderRepository.existsByIdAndMemberId(orderId, memberId)) {
            throw notFound();
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> listAll(OrderStatus status, int page) {
        if (page < 0) {
            throw ApiException.badRequest("페이지 정보가 올바르지 않습니다.");
        }
        var pageable = PageRequest.of(page, ADMIN_PAGE_SIZE, Sort.by(Sort.Direction.DESC, "id"));
        var orders = orderRepository.findAllByStatus(status, pageable);
        return PageResponse.from(new PageImpl<>(toResponses(orders.getContent()), pageable, orders.getTotalElements()));
    }

    /** 판매 중인지는 주문마다 묻지 않고 한 번에 확인합니다. */
    private List<OrderResponse> toResponses(List<Order> orders) {
        var productIds = orders.stream().flatMap(o -> o.getItems().stream()).map(OrderItem::getProductId)
                .collect(Collectors.toSet());
        var onSaleIds = productRepository.findOnSaleIds(productIds);
        return orders.stream().map(order -> OrderResponse.from(order, onSaleIds)).toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<BrandShipment> listShipments(Long brandId, OrderStatus status, int page) {
        if (page < 0) {
            throw ApiException.badRequest("페이지 정보가 올바르지 않습니다.");
        }
        var pageable = PageRequest.of(page, ADMIN_PAGE_SIZE, Sort.by(Sort.Direction.DESC, "id"));
        return PageResponse.from(shipmentRepository.findByBrand(brandId, status, pageable).map(BrandShipment::from));
    }

    /** 브랜드 담당자가 배송 상태를 바꿉니다. 여러 브랜드가 섞인 주문은 플랫폼이 보내므로 바꿀 수 없습니다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void changeStatusByBrand(Long brandId, Long shipmentId, OrderStatus next) {
        // 잠그기 전에 주문을 읽어 두면 잠근 뒤에도 옛 상태가 보이므로 번호와 수만 확인합니다. 둘 다 주문한 뒤에 바뀌지 않습니다.
        Long orderId = shipmentRepository.findOrderId(shipmentId, brandId).orElseThrow(OrderService::notFound);
        if (shipmentRepository.countByOrderId(orderId) > 1) {
            throw ApiException.conflict("여러 브랜드가 섞인 주문은 플랫폼이 배송합니다.");
        }
        changeStatus(orderId, next);
    }

    /**
     * 배송이 끝나면 구매 적립금을 쌓습니다. 배송 전에 미리 쓴 리뷰의 적립금은 이벤트를 받은 리뷰 모듈이
     * 같은 트랜잭션에서 쌓습니다.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void changeStatus(Long orderId, OrderStatus next) {
        Order order = orderRepository.findForUpdate(orderId).orElseThrow(OrderService::notFound);
        var changed = order.changeStatus(next);
        if (next == OrderStatus.DELIVERED) {
            Long memberId = order.getMember().getId();
            pointService.changeByOrder(memberId, PointType.ORDER_REWARD, order.earnedPoints(), orderId);
            events.publishEvent(new OrderDelivered(memberId, changed.stream().flatMap(s -> s.getItems().stream())
                    .map(OrderItem::getProductId).distinct().toList()));
            events.publishEvent(new OrderSalesChanged(order.getOrderedAt()));
        }
    }

    private static ApiException notFound() {
        return ApiException.notFound("주문을 찾을 수 없습니다.");
    }
}
