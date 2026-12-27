package com.gyeol.shop.order;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.common.PageResponse;
import com.gyeol.shop.point.PointService;
import com.gyeol.shop.point.PointType;
import com.gyeol.shop.product.ProductOptionRepository;
import com.gyeol.shop.product.ProductRepository;
import com.gyeol.shop.product.StockService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 반품과 교환을 바꾸는 작업은 모두 주문 행을 먼저 잠가서, 같은 주문의 신청과 처리가 겹치지 않게 합니다. */
@Service
@RequiredArgsConstructor
public class ReturnService {

    private static final int ADMIN_PAGE_SIZE = 20;

    private final OrderReturnRepository returnRepository;
    private final OrderRepository orderRepository;
    private final ProductOptionRepository optionRepository;
    private final ProductRepository productRepository;
    private final StockService stockService;
    private final PointService pointService;
    private final ApplicationEventPublisher events;

    public record ReturnResponse(Long id, ReturnStatus status, int quantity, ReturnReason reason, String detail,
                                 String exchangeSize, long refundPrice, long refundPoints, long revokedPoints,
                                 String rejectReason, Instant requestedAt, Instant processedAt) {
        static ReturnResponse from(OrderReturn r) {
            return new ReturnResponse(r.getId(), r.getStatus(), r.getQuantity(), r.getReason(), r.getDetail(),
                    r.getExchangeSize(), r.getRefundPrice(), r.getRefundPoints(), r.getRevokedPoints(),
                    r.getRejectReason(), r.getRequestedAt(), r.getProcessedAt());
        }
    }

    public record AdminReturnResponse(ReturnResponse info, Long orderId, String receiverName, String phone,
                                      String address, String productName, String size) {
        static AdminReturnResponse from(OrderReturn r) {
            OrderItem item = r.getOrderItem();
            Order order = item.getOrder();
            return new AdminReturnResponse(ReturnResponse.from(r), order.getId(), order.getReceiverName(),
                    order.getPhone(), order.getAddress(), item.getProductName(), item.getSize());
        }
    }

    /** 교환이면 보낼 사이즈의 재고를 신청할 때 잡아 둬서, 처리하는 사이 품절되지 않게 합니다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Long request(Long memberId, Long orderId, Long orderItemId, int quantity, ReturnReason reason, String detail,
                        String exchangeSize) {
        Order order = orderRepository.findForUpdate(orderId, memberId)
                .orElseThrow(() -> ApiException.notFound("주문을 찾을 수 없습니다."));
        String text = detail == null || detail.isBlank() ? null : detail.strip();
        OrderReturn orderReturn = order.requestReturn(orderItemId, quantity, reason, text, exchangeSize);
        if (orderReturn.isExchange()) {
            optionRepository.findIdByProductAndSize(orderReturn.getOrderItem().getProductId(), exchangeSize)
                    .flatMap(id -> optionRepository.findAllForUpdate(List.of(id)).stream().findFirst())
                    // DB는 대소문자를 가리지 않고 찾으므로 정확히 같은 사이즈인지 확인합니다.
                    .filter(option -> option.getSize().equals(exchangeSize))
                    .orElseThrow(() -> ApiException.notFound("바꿀 사이즈를 찾을 수 없습니다."))
                    .decreaseStock(quantity);
        }
        return returnRepository.save(orderReturn).getId();
    }

    /**
     * 상품을 돌려받은 뒤 환불하거나 새 사이즈를 보냅니다. 카드로 결제한 주문이면 결제 모듈이 이벤트를 받아 환불합니다.
     * 교환은 팔린 수량이 그대로이므로 판매량을 바꾸지 않습니다.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void complete(Long returnId) {
        OrderReturn orderReturn = findForUpdate(returnId);
        orderReturn.complete();

        OrderItem item = orderReturn.getOrderItem();
        if (orderReturn.getReason().restocks()) {
            restock(item, item.getSize(), orderReturn.getQuantity());
        }
        if (!orderReturn.isExchange()) {
            returnPoints(orderReturn);
            productRepository.changeSalesCount(item.getProductId(), -orderReturn.getQuantity());
            events.publishEvent(new OrderSalesChanged(item.getOrder().getOrderedAt()));
            if (orderReturn.getRefundPrice() > 0) {
                events.publishEvent(new OrderRefunded(item.getOrder().getId(), orderReturn.getRefundPrice(), "반품"));
            }
        }
    }

    /** 쓴 적립금은 돌려주고, 쌓인 구매 적립은 되돌립니다. 리뷰 적립은 이벤트를 받은 리뷰 모듈이 되돌립니다. */
    private void returnPoints(OrderReturn orderReturn) {
        OrderItem item = orderReturn.getOrderItem();
        Order order = item.getOrder();
        Long memberId = order.getMember().getId();
        pointService.changeByOrder(memberId, PointType.ORDER_REFUND, orderReturn.getRefundPoints(), order.getId());
        long revoked = order.revokePoints(orderReturn);
        // 따로 배송하던 때의 주문은 다른 브랜드의 배송이 남았을 수 있습니다. 그러면 구매 적립을 아직 쌓지 않았으므로 쌓을 때 뺍니다.
        if (order.getStatus() == OrderStatus.DELIVERED) {
            pointService.changeByOrder(memberId, PointType.ORDER_REVOKE, -revoked, order.getId());
        }
        // 리뷰 모듈이 회원 행을 잠그므로, 상품 행을 바꾸기 전에 내야 잠그는 순서가 지켜집니다.
        events.publishEvent(new ProductReturned(memberId, item.getProductId()));
    }

    /** 교환을 거절하면 신청할 때 잡아 둔 재고를 풀어 줍니다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void reject(Long returnId, String rejectReason) {
        OrderReturn orderReturn = findForUpdate(returnId);
        orderReturn.reject(rejectReason.strip());
        if (orderReturn.isExchange()) {
            restock(orderReturn.getOrderItem(), orderReturn.getExchangeSize(), orderReturn.getQuantity());
        }
    }

    /** 브랜드 담당자가 신청을 처리하기 전에 부릅니다. 주문한 상품의 브랜드는 바뀌지 않으므로 잠그지 않아도 됩니다. */
    @Transactional(readOnly = true)
    public void requireBrand(Long returnId, Long brandId) {
        if (!returnRepository.existsInBrand(returnId, brandId)) {
            throw notFound();
        }
    }

    /** brandId가 null이면 모든 브랜드의 신청입니다. */
    @Transactional(readOnly = true)
    public PageResponse<AdminReturnResponse> list(Long brandId, ReturnStatus status, int page) {
        if (page < 0) {
            throw ApiException.badRequest("페이지 정보가 올바르지 않습니다.");
        }
        var pageable = PageRequest.of(page, ADMIN_PAGE_SIZE, Sort.by(Sort.Direction.DESC, "id"));
        return PageResponse.from(returnRepository.findAllByStatus(status, brandId, pageable).map(AdminReturnResponse::from));
    }

    /** 주문 뒤에 없어진 옵션은 되돌릴 재고가 없으므로 넘어갑니다. */
    private void restock(OrderItem item, String size, int quantity) {
        optionRepository.findIdByProductAndSize(item.getProductId(), size)
                .ifPresent(id -> stockService.restore(Map.of(id, quantity)));
    }

    /** 주문을 잠근 다음에 신청을 읽어야 먼저 끝난 처리 결과가 보입니다. */
    private OrderReturn findForUpdate(Long returnId) {
        return returnRepository.findOrderId(returnId)
                .flatMap(orderRepository::findForUpdate)
                .flatMap(order -> returnRepository.findById(returnId))
                .orElseThrow(ReturnService::notFound);
    }

    private static ApiException notFound() {
        return ApiException.notFound("신청을 찾을 수 없습니다.");
    }
}
