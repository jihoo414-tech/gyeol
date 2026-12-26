package com.gyeol.shop.order;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.coupon.MemberCoupon;
import com.gyeol.shop.member.Member;
import com.gyeol.shop.product.ProductOption;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.*;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "orders", indexes = @Index(name = "idx_orders_status", columnList = "status"))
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

    /** 할인을 뺀 결제 금액(원) */
    @Column(nullable = false)
    private long totalPrice;

    @Column(nullable = false)
    private long discountPrice;

    /** 취소할 때 되돌릴 쿠폰. 쓰지 않았으면 null입니다. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_coupon_id")
    private MemberCoupon memberCoupon;

    /** 주문에 쓴 쿠폰 이름. 쓰지 않았으면 null입니다. */
    @Column(length = 50)
    private String couponName;

    @Column(nullable = false)
    private Instant orderedAt;

    @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<OrderItem> items = new ArrayList<>();

    public Order(Member member, String receiverName, String phone, String address) {
        this.member = member;
        this.receiverName = receiverName;
        this.phone = phone;
        this.address = address;
        this.status = OrderStatus.PAID;
        this.orderedAt = Instant.now();
    }

    public void addItem(ProductOption option, int quantity) {
        OrderItem item = new OrderItem(this, option, quantity);
        items.add(item);
        totalPrice += item.getLinePrice();
    }

    /** 상품을 모두 담은 뒤에 불러야 합니다. */
    public void applyCoupon(MemberCoupon memberCoupon) {
        this.memberCoupon = memberCoupon;
        discountPrice = memberCoupon.use(totalPrice);
        couponName = memberCoupon.getCoupon().getName();
        totalPrice -= discountPrice;
    }

    void changeStatus(OrderStatus next) {
        if (!status.canChangeTo(next)) {
            throw ApiException.conflict("주문 상태가 이미 바뀌었거나 바꿀 수 없는 단계입니다. 새로고침해 주세요.");
        }
        status = next;
    }

    /** 주문 금액과 쿠폰 이름은 내역으로 남깁니다. */
    void cancel() {
        if (status == OrderStatus.CANCELED) {
            throw ApiException.conflict("이미 취소한 주문입니다.");
        }
        if (!status.canCancel()) {
            throw ApiException.conflict("배송을 시작한 주문은 취소할 수 없습니다.");
        }
        status = OrderStatus.CANCELED;
        if (memberCoupon != null) {
            memberCoupon.restore();
        }
    }
}
