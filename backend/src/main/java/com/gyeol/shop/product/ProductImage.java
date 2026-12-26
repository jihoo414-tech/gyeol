package com.gyeol.shop.product;

import jakarta.persistence.*;
import lombok.*;

/** 상품과 사진(Image)을 잇습니다. 순서가 가장 앞선 사진이 대표 사진입니다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ProductImage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id")
    private Product product;

    @Column(nullable = false, unique = true, columnDefinition = "char(36)")
    private String imageId;

    @Setter(AccessLevel.PACKAGE)
    @Column(nullable = false)
    private int sortOrder;

    ProductImage(Product product, String imageId, int sortOrder) {
        this.product = product;
        this.imageId = imageId;
        this.sortOrder = sortOrder;
    }
}
