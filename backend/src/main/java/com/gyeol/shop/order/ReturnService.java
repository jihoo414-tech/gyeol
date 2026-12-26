package com.gyeol.shop.order;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.common.PageResponse;
import com.gyeol.shop.product.ProductOptionRepository;
import com.gyeol.shop.product.ProductRepository;
import com.gyeol.shop.product.StockService;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** 반품을 바꾸는 작업은 모두 주문 행을 먼저 잠가서, 같은 주문의 신청과 처리가 겹치지 않게 합니다. */
@Service
@RequiredArgsConstructor
public class ReturnService {

    private static final int ADMIN_PAGE_SIZE = 20;

    private final OrderReturnRepository returnRepository;
    private final OrderRepository orderRepository;
    private final ProductOptionRepository optionRepository;
    private final ProductRepository productRepository;
    private final StockService stockService;

    public record ReturnResponse(Long id, ReturnStatus status, int quantity, ReturnReason reason, String detail,
                                 long refundPrice, String rejectReason, Instant requestedAt, Instant processedAt) {
        static ReturnResponse from(OrderReturn r) {
            return new ReturnResponse(r.getId(), r.getStatus(), r.getQuantity(), r.getReason(), r.getDetail(),
                    r.getRefundPrice(), r.getRejectReason(), r.getRequestedAt(), r.getProcessedAt());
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

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public Long request(Long memberId, Long orderId, Long orderItemId, int quantity, ReturnReason reason, String detail) {
        Order order = orderRepository.findForUpdate(orderId, memberId)
                .orElseThrow(() -> ApiException.notFound("주문을 찾을 수 없습니다."));
        String text = detail == null || detail.isBlank() ? null : detail.strip();
        return returnRepository.save(order.requestReturn(orderItemId, quantity, reason, text)).getId();
    }

    /** 상품을 돌려받은 뒤 환불합니다. 결제가 모의라서 환불도 금액만 기록합니다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void complete(Long returnId) {
        OrderReturn orderReturn = findForUpdate(returnId);
        orderReturn.complete();

        OrderItem item = orderReturn.getOrderItem();
        if (orderReturn.getReason().restocks()) {
            // 주문 뒤에 없어진 옵션은 되돌릴 재고가 없으므로 넘어갑니다.
            optionRepository.findIdByProductAndSize(item.getProductId(), item.getSize())
                    .ifPresent(id -> stockService.restore(Map.of(id, orderReturn.getQuantity())));
        }
        productRepository.changeSalesCount(item.getProductId(), -orderReturn.getQuantity());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void reject(Long returnId, String rejectReason) {
        findForUpdate(returnId).reject(rejectReason.strip());
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminReturnResponse> listAll(ReturnStatus status, int page) {
        if (page < 0) {
            throw ApiException.badRequest("페이지 정보가 올바르지 않습니다.");
        }
        var pageable = PageRequest.of(page, ADMIN_PAGE_SIZE, Sort.by(Sort.Direction.DESC, "id"));
        return PageResponse.from(returnRepository.findAllByStatus(status, pageable).map(AdminReturnResponse::from));
    }

    /** 주문을 잠근 다음에 반품을 읽어야 먼저 끝난 처리 결과가 보입니다. */
    private OrderReturn findForUpdate(Long returnId) {
        return returnRepository.findOrderId(returnId)
                .flatMap(orderRepository::findForUpdate)
                .flatMap(order -> returnRepository.findById(returnId))
                .orElseThrow(() -> ApiException.notFound("반품을 찾을 수 없습니다."));
    }
}
