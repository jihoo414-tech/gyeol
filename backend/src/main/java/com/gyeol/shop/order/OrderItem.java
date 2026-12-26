package com.gyeol.shop.order;

import com.gyeol.shop.product.Category;
import com.gyeol.shop.product.ProductOption;
import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import lombok.*;

/** 상품 정보가 나중에 바뀌어도 주문 내역은 그대로 남도록 주문 시점의 값을 복사합니다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(indexes = @Index(name = "idx_order_item_product", columnList = "productId"))
public class OrderItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id")
    private Order order;

    @Column(nullable = false)
    private Long productId;

    @Column(nullable = false, length = 50)
    private String brandName;

    @Column(nullable = false, length = 100)
    private String productName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Category category;

    @Column(nullable = false, length = 7)
    private String colorHex;

    /** 주문할 때의 대표 사진. 없었으면 null입니다. */
    @Column(columnDefinition = "char(36)")
    private String imageId;

    @Column(name = "size_name", nullable = false, length = 20)
    private String size;

    @Column(nullable = false)
    private int unitPrice;

    @Column(nullable = false)
    private int quantity;

    /** 반품이 완료된 수량 */
    @Column(nullable = false)
    private int returnedQuantity;

    @OneToMany(mappedBy = "orderItem")
    @OrderBy("id")
    private List<OrderReturn> returns = new ArrayList<>();

    OrderItem(Order order, ProductOption option, int quantity) {
        var product = option.getProduct();
        this.order = order;
        this.productId = product.getId();
        this.brandName = product.getBrand().getName();
        this.productName = product.getName();
        this.category = product.getCategory();
        this.colorHex = product.getColorHex();
        this.imageId = product.getMainImageId();
        this.size = option.getSize();
        this.unitPrice = product.getSalePrice();
        this.quantity = quantity;
    }

    public long getLinePrice() {
        return (long) unitPrice * quantity;
    }

    /** 아직 반품이나 교환을 신청하지 않은 수량. 거절된 신청은 다시 신청할 수 있으므로 빼지 않습니다. */
    int getUnreturnedQuantity() {
        return quantity - activeReturns().mapToInt(OrderReturn::getQuantity).sum();
    }

    /** 환불하지 않은 수량. 교환한 상품은 환불하지 않았으므로 여기에 들어갑니다. */
    int getUnrefundedQuantity() {
        return quantity - activeReturns().filter(r -> !r.isExchange()).mapToInt(OrderReturn::getQuantity).sum();
    }

    /** 신청했거나 완료한 반품의 환불 금액 */
    long getRefundPrice() {
        return activeReturns().mapToLong(OrderReturn::getRefundPrice).sum();
    }

    OrderReturn addReturn(int quantity, ReturnReason reason, String detail, String exchangeSize,
                          long refundPrice) {
        OrderReturn orderReturn = new OrderReturn(this, quantity, reason, detail, exchangeSize, refundPrice);
        returns.add(orderReturn);
        return orderReturn;
    }

    void addReturned(int quantity) {
        returnedQuantity += quantity;
    }

    private Stream<OrderReturn> activeReturns() {
        return returns.stream().filter(r -> r.getStatus() != ReturnStatus.REJECTED);
    }
}
