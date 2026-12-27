package com.gyeol.shop.order;

import com.gyeol.shop.product.Brand;
import jakarta.persistence.*;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.*;

/**
 * 한 주문에서 같은 브랜드의 상품 묶음. 브랜드의 주문, 반품, 매출을 찾는 기준입니다.
 * 상태는 주문과 함께 바뀌므로 주문 행을 잠그고 Order를 거쳐 바꿉니다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"order_id", "brand_id"}),
        indexes = {
                @Index(name = "idx_shipment_brand_status", columnList = "brand_id, status"),
                @Index(name = "idx_shipment_delivered_at", columnList = "deliveredAt")})
public class Shipment {

    /** 배송이 끝난 뒤 반품과 교환을 신청할 수 있는 기간 */
    public static final Duration RETURN_PERIOD = Duration.ofDays(7);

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

    /** 주문할 때의 판매 수수료율(%). 브랜드의 수수료율을 나중에 바꿔도 그대로입니다. */
    @Column(nullable = false)
    private int commissionRate;

    @OneToMany(mappedBy = "shipment")
    @OrderBy("id")
    private List<OrderItem> items = new ArrayList<>();

    Shipment(Order order, Brand brand) {
        this.order = order;
        this.brand = brand;
        this.status = OrderStatus.PAID;
        this.commissionRate = brand.getCommissionRate();
    }

    void changeStatus(OrderStatus next, Instant now) {
        status = next;
        if (next == OrderStatus.DELIVERED) {
            deliveredAt = now;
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
