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

    public void decreaseStock(int quantity) {
        if (stock < quantity) {
            throw ApiException.conflict("%s (%s)의 재고가 부족합니다. 남은 수량: %d개"
                    .formatted(product.getName(), size, stock));
        }
        stock -= quantity;
    }

    public void increaseStock(int quantity) {
        stock += quantity;
    }
}
