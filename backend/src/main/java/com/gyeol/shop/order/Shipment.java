package com.gyeol.shop.order;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.product.Brand;
import jakarta.persistence.*;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.*;

/**
 * 한 주문에서 같은 브랜드가 함께 보내는 상품 묶음. 브랜드마다 따로 보내므로 배송 상태와 반품 기간도 따로입니다.
 * 상태를 바꿀 때는 주문 행을 잠그고 Order를 거쳐야 주문의 상태도 함께 맞춰집니다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"order_id", "brand_id"}),
        indexes = @Index(name = "idx_shipment_brand_status", columnList = "brand_id, status"))
public class Shipment {

    /** 배송이 끝난 뒤 반품과 교환을 신청할 수 있는 기간 */
    static final Duration RETURN_PERIOD = Duration.ofDays(7);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id")
    private Order order;

    /** 주문할 때의 브랜드. 상품의 브랜드를 나중에 바꿔도 그대로입니다. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "brand_id")
    private Brand brand;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderStatus status;

    /** 배송이 끝나지 않았으면 null입니다. */
    private Instant deliveredAt;

    @OneToMany(mappedBy = "shipment")
    @OrderBy("id")
    private List<OrderItem> items = new ArrayList<>();

    Shipment(Order order, Brand brand) {
        this.order = order;
        this.brand = brand;
        this.status = OrderStatus.PAID;
    }

    void changeStatus(OrderStatus next) {
        if (!status.canChangeTo(next)) {
            throw ApiException.conflict("주문 상태가 이미 바뀌었거나 바꿀 수 없는 단계입니다. 새로고침해 주세요.");
        }
        status = next;
        if (next == OrderStatus.DELIVERED) {
            deliveredAt = Instant.now();
        }
    }

    void cancel() {
        status = OrderStatus.CANCELED;
    }

    /** 배송이 끝나지 않았으면 null입니다. */
    public Instant getReturnableUntil() {
        return deliveredAt == null ? null : deliveredAt.plus(RETURN_PERIOD);
    }

    boolean isReturnable() {
        return status == OrderStatus.DELIVERED && Instant.now().isBefore(getReturnableUntil());
    }
}
