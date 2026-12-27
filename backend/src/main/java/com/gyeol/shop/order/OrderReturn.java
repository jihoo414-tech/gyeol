package com.gyeol.shop.order;

import com.gyeol.shop.common.ApiException;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

/** 주문 상품 한 줄의 반품이나 교환 신청. 수량을 나눠 여러 번 신청할 수 있습니다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(indexes = {
        @Index(name = "idx_order_return_status", columnList = "status"),
        @Index(name = "idx_order_return_processed_at", columnList = "processedAt")})
public class OrderReturn {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_item_id")
    private OrderItem orderItem;

    @Column(nullable = false)
    private int quantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReturnReason reason;

    /** 구매자가 적은 설명. 없으면 null입니다. */
    @Column(length = 500)
    private String detail;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReturnStatus status;

    /** 교환해서 받을 사이즈. 반품이면 null입니다. */
    @Column(length = 20)
    private String exchangeSize;

    /** 신청할 때 정한 환불 금액(원). 교환은 0입니다. */
    @Column(nullable = false)
    private long refundPrice;

    /** 신청할 때 정한, 돌려줄 적립금(원) */
    @Column(nullable = false)
    private long refundPoints;

    /** 완료하면서 되돌린 구매 적립금(원) */
    @Setter(AccessLevel.PACKAGE)
    @Column(nullable = false)
    private long revokedPoints;

    /** 거절하지 않았으면 null입니다. */
    @Column(length = 200)
    private String rejectReason;

    @Column(nullable = false)
    private Instant requestedAt;

    /** 완료하거나 거절한 시각. 아직이면 null입니다. */
    private Instant processedAt;

    OrderReturn(OrderItem orderItem, int quantity, ReturnReason reason, String detail, String exchangeSize,
                long refundPrice, long refundPoints) {
        this.orderItem = orderItem;
        this.quantity = quantity;
        this.reason = reason;
        this.detail = detail;
        this.exchangeSize = exchangeSize;
        this.refundPrice = refundPrice;
        this.refundPoints = refundPoints;
        this.status = ReturnStatus.REQUESTED;
        this.requestedAt = Instant.now();
    }

    boolean isExchange() {
        return exchangeSize != null;
    }

    /** 교환은 팔린 수량이 그대로이므로 반품한 수량에 더하지 않습니다. */
    void complete() {
        process(ReturnStatus.COMPLETED);
        if (!isExchange()) {
            orderItem.addReturned(quantity);
        }
    }

    void reject(String rejectReason) {
        process(ReturnStatus.REJECTED);
        this.rejectReason = rejectReason;
    }

    private void process(ReturnStatus next) {
        if (status != ReturnStatus.REQUESTED) {
            throw ApiException.conflict("이미 처리한 신청입니다. 새로고침해 주세요.");
        }
        status = next;
        processedAt = Instant.now();
    }
}
