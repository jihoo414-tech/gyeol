package com.gyeol.shop.product;

import com.gyeol.shop.common.ApiException;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"product_id", "size_name"}))
public class ProductOption {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id")
    private Product product;

    @Column(name = "size_name", nullable = false, length = 20)
    private String size;

    @Column(nullable = false)
    private int stock;

    ProductOption(Product product, String size, int stock) {
        this.product = product;
        this.size = size;
        this.stock = stock;
    }

    /** 지금 살 수 있는 수량. 판매를 중지한 상품은 0입니다. */
    public int getAvailableStock() {
        return product.isOnSale() ? stock : 0;
    }

    public void decreaseStock(int quantity) {
        if (!product.isOnSale()) {
            throw ApiException.conflict("판매가 중지된 상품입니다: " + product.getName());
        }
        if (stock < quantity) {
            throw ApiException.conflict("%s (%s)의 재고가 부족합니다. 남은 수량: %d개"
                    .formatted(product.getName(), size, stock));
        }
        stock -= quantity;
    }

    void adjustStock(int change) {
        if (stock + change < 0) {
            throw ApiException.conflict("재고보다 많이 줄일 수 없습니다. 현재 재고: %d개".formatted(stock));
        }
        stock += change;
    }

    /** 재입고 알림도 보내야 하므로 다른 패키지에서는 StockService.restore를 씁니다. */
    void increaseStock(int quantity) {
        stock += quantity;
    }
}
