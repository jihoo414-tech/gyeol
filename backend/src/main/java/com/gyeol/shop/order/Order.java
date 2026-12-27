package com.gyeol.shop.order;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.coupon.MemberCoupon;
import com.gyeol.shop.member.Member;
import com.gyeol.shop.product.Brand;
import com.gyeol.shop.product.ProductOption;
import jakarta.persistence.*;
import java.math.BigInteger;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.ToLongFunction;
import lombok.*;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "orders", indexes = {
        @Index(name = "idx_orders_status", columnList = "status"),
        @Index(name = "idx_orders_ordered_at", columnList = "orderedAt")})
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id")
    private Member member;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private OrderStatus status;

    @Column(nullable = false, length = 30)
    private String receiverName;

    @Column(nullable = false, length = 20)
    private String phone;

    @Column(nullable = false, length = 200)
    private String address;

    /** 쿠폰 할인과 적립금을 뺀 결제 금액(원) */
    @Column(nullable = false)
    private long totalPrice;

    @Column(nullable = false)
    private long discountPrice;

    /** 주문에 쓴 적립금(원) */
    @Column(nullable = false)
    private long usedPoints;

    /** 배송이 끝나면 쌓을 적립금(원). 비율이 바뀌어도 그대로이도록 주문할 때 정합니다. */
    @Column(nullable = false)
    private long rewardPoints;

    /** 취소할 때 되돌릴 쿠폰. 쓰지 않았으면 null입니다. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_coupon_id")
    private MemberCoupon memberCoupon;

    /** 주문에 쓴 쿠폰 이름. 쓰지 않았으면 null입니다. */
    @Column(length = 50)
    private String couponName;

    @Column(nullable = false)
    private Instant orderedAt;

    /** 배송이 끝나지 않았으면 null입니다. */
    private Instant deliveredAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<Shipment> shipments = new ArrayList<>();

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<OrderItem> items = new ArrayList<>();

    /** status는 PAID나 PAYMENT_PENDING입니다. */
    Order(Member member, OrderStatus status, String receiverName, String phone, String address) {
        this.member = member;
        this.receiverName = receiverName;
        this.phone = phone;
        this.address = address;
        this.status = status;
        this.orderedAt = Instant.now();
    }

    public void addItem(ProductOption option, int unitPrice, int quantity) {
        OrderItem item = new OrderItem(this, shipmentOf(option.getProduct().getBrand()), option, unitPrice, quantity);
        items.add(item);
        totalPrice += item.getLinePrice();
    }

    private Shipment shipmentOf(Brand brand) {
        return shipments.stream().filter(s -> s.getBrand().getId().equals(brand.getId())).findFirst()
                .orElseGet(() -> {
                    Shipment shipment = new Shipment(this, brand);
                    shipments.add(shipment);
                    return shipment;
                });
    }

    /** 상품을 모두 담은 뒤에 불러야 합니다. */
    public void applyCoupon(MemberCoupon memberCoupon) {
        this.memberCoupon = memberCoupon;
        discountPrice = memberCoupon.use(totalPrice);
        couponName = memberCoupon.getCoupon().getName();
        totalPrice -= discountPrice;
    }

    /** 쿠폰을 적용한 뒤에 불러야 합니다. */
    void usePoints(long points, long balance) {
        if (points == 0) {
            return;
        }
        if (points > balance) {
            throw ApiException.conflict("쓸 수 있는 적립금은 %,d원입니다.".formatted(Math.max(0, balance)));
        }
        if (points > totalPrice) {
            throw ApiException.conflict("적립금은 결제 금액 %,d원까지 쓸 수 있습니다.".formatted(totalPrice));
        }
        usedPoints = points;
        totalPrice -= points;
    }

    void setRewardPoints(long rewardPoints) {
        this.rewardPoints = rewardPoints;
    }

    /** 여러 브랜드가 섞인 주문은 플랫폼이 모아서 한 번에 보내고, 한 브랜드의 주문은 브랜드가 직접 보냅니다. */
    boolean isPlatformShipping() {
        return shipments.size() > 1;
    }

    /**
     * 모든 브랜드의 상품을 함께 다음 단계로 넘기고, 이번에 바뀐 묶음을 돌려줍니다.
     * 브랜드마다 따로 배송하던 때의 주문은 먼저 나아간 묶음이 있을 수 있어, 가장 늦은 묶음부터 따라잡게 합니다.
     */
    List<Shipment> changeStatus(OrderStatus next) {
        if (!status.canChangeTo(next)) {
            throw ApiException.conflict("주문 상태가 이미 바뀌었거나 바꿀 수 없는 단계입니다. 새로고침해 주세요.");
        }
        Instant now = Instant.now();
        var changed = shipments.stream().filter(s -> s.getStatus() == status).toList();
        changed.forEach(s -> s.changeStatus(next, now));
        status = next;
        if (next == OrderStatus.DELIVERED) {
            deliveredAt = now;
        }
        return changed;
    }

    /** 반품을 신청할 수 있는 마지막 시각. 배송이 끝난 상품이 없으면 null입니다. */
    Instant getReturnableUntil() {
        return shipments.stream().map(Shipment::getReturnableUntil).filter(Objects::nonNull)
                .max(Comparator.naturalOrder()).orElse(null);
    }

    boolean canCancel() {
        return shipments.stream().allMatch(s -> s.getStatus().canCancel());
    }

    /** exchangeSize가 있으면 교환, null이면 반품입니다. */
    OrderReturn requestReturn(Long orderItemId, int quantity, ReturnReason reason, String detail, String exchangeSize) {
        String kind = exchangeSize == null ? "반품" : "교환";
        OrderItem item = items.stream().filter(i -> i.getId().equals(orderItemId)).findFirst()
                .orElseThrow(() -> ApiException.notFound("주문한 상품을 찾을 수 없습니다."));
        if (item.getShipment().getStatus() != OrderStatus.DELIVERED) {
            throw ApiException.conflict("배송이 끝난 상품만 %s할 수 있습니다.".formatted(kind));
        }
        if (!item.getShipment().isReturnable()) {
            throw ApiException.conflict("%s 신청 기간이 지났습니다. 배송 완료 후 %d일까지 신청할 수 있습니다."
                    .formatted(kind, Shipment.RETURN_PERIOD.toDays()));
        }
        if (quantity > item.getUnreturnedQuantity()) {
            throw ApiException.conflict("%s할 수 있는 수량은 %d개입니다.".formatted(kind, item.getUnreturnedQuantity()));
        }
        if (item.getSize().equals(exchangeSize)) {
            throw ApiException.conflict("주문한 사이즈와 다른 사이즈를 골라 주세요.");
        }
        if (exchangeSize != null) {
            return item.addReturn(quantity, reason, detail, exchangeSize, 0, 0);
        }
        return item.addReturn(quantity, reason, detail, null,
                refundShare(item, quantity, totalPrice, OrderReturn::getRefundPrice),
                refundShare(item, quantity, usedPoints, OrderReturn::getRefundPoints));
    }

    /**
     * 결제 금액이나 쓴 적립금(total) 가운데 이번에 돌려줄 몫입니다. 상품 금액 비율로 나눠 원 아래는 버리고,
     * 마지막 남은 상품을 반품할 때 나머지를 모두 돌려줘서 전부 반품하면 환불 합계가 total과 같아집니다.
     */
    private long refundShare(OrderItem item, int quantity, long total, ToLongFunction<OrderReturn> refunded) {
        int unrefunded = items.stream().mapToInt(OrderItem::getUnrefundedQuantity).sum();
        if (quantity == unrefunded) {
            return total - items.stream().flatMap(OrderItem::activeReturns).mapToLong(refunded).sum();
        }
        return share(total, (long) item.getUnitPrice() * quantity, totalPrice + usedPoints + discountPrice);
    }

    /** total * part / whole. 큰 주문은 곱한 값이 long을 넘으므로 BigInteger로 계산합니다. 0원 주문은 나눌 금액이 없어 0입니다. */
    private static long share(long total, long part, long whole) {
        if (whole == 0) {
            return 0;
        }
        return BigInteger.valueOf(total).multiply(BigInteger.valueOf(part))
                .divide(BigInteger.valueOf(whole)).longValueExact();
    }

    /**
     * 완료한 반품 때문에 되돌릴 구매 적립금입니다. 환불하고 남은 결제 금액의 비율만큼만 남기므로,
     * 전부 반품하면 쌓은 적립금을 모두 되돌립니다. 따로 배송하던 때의 주문이라 아직 쌓지 않았으면 쌓을 때 뺍니다.
     */
    long revokePoints(OrderReturn completed) {
        if (rewardPoints == 0) {
            return 0;
        }
        var returns = items.stream().flatMap(i -> i.getReturns().stream())
                .filter(r -> r.getStatus() == ReturnStatus.COMPLETED).toList();
        long paid = totalPrice - returns.stream().mapToLong(OrderReturn::getRefundPrice).sum();
        long revoked = returns.stream().mapToLong(OrderReturn::getRevokedPoints).sum();
        completed.setRevokedPoints(rewardPoints - revoked - share(rewardPoints, paid, totalPrice));
        return completed.getRevokedPoints();
    }

    /** 배송이 끝났을 때 쌓을 적립금. 따로 배송하던 때의 주문에서 먼저 받은 상품을 반품했으면 그만큼 뺍니다. */
    long earnedPoints() {
        return rewardPoints - items.stream().flatMap(i -> i.getReturns().stream())
                .mapToLong(OrderReturn::getRevokedPoints).sum();
    }

    /** 주문 금액과 쿠폰 이름은 내역으로 남깁니다. */
    void cancel() {
        if (status == OrderStatus.CANCELED) {
            throw ApiException.conflict("이미 취소한 주문입니다.");
        }
        if (status == OrderStatus.PAYMENT_PENDING) {
            throw ApiException.conflict("결제를 확인하고 있습니다. 확인이 끝난 뒤에 취소해 주세요.");
        }
        if (status == OrderStatus.PAYMENT_FAILED) {
            throw ApiException.conflict("결제되지 않은 주문입니다.");
        }
        if (!canCancel()) {
            throw ApiException.conflict("배송을 시작한 주문은 취소할 수 없습니다.");
        }
        close(OrderStatus.CANCELED);
    }

    void completePayment() {
        requirePending();
        status = OrderStatus.PAID;
        shipments.forEach(s -> s.changeStatus(OrderStatus.PAID, null));
    }

    void failPayment() {
        requirePending();
        close(OrderStatus.PAYMENT_FAILED);
    }

    private void requirePending() {
        if (status != OrderStatus.PAYMENT_PENDING) {
            throw new IllegalStateException("결제를 기다리는 주문이 아닙니다: " + id + ", " + status);
        }
    }

    private void close(OrderStatus closed) {
        status = closed;
        shipments.forEach(s -> s.changeStatus(closed, null));
        if (memberCoupon != null) {
            memberCoupon.restore();
        }
    }
}
