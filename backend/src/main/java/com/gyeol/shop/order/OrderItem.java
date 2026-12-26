package com.gyeol.shop.order;

import com.gyeol.shop.product.Category;
import com.gyeol.shop.product.ProductOption;
import jakarta.persistence.*;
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
}
