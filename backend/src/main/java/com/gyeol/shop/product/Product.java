package com.gyeol.shop.product;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.*;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(indexes = @Index(name = "idx_product_category", columnList = "category"))
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Brand brand;

    @Column(nullable = false, length = 100)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Category category;

    @Column(nullable = false, length = 1000)
    private String description;

    /** 정가(원) */
    @Column(nullable = false)
    private int listPrice;

    @Column(nullable = false)
    private int discountRate;

    /** 실제 판매가(원). 가격순 정렬에 쓰려고 저장해 둡니다. */
    @Column(nullable = false)
    private int salePrice;

    @Column(nullable = false, length = 7)
    private String colorHex;

    @Column(nullable = false)
    private long salesCount;

    @Column(nullable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "product", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<ProductOption> options = new ArrayList<>();

    @Builder
    private Product(Brand brand, String name, Category category, String description,
                    int listPrice, int discountRate, String colorHex, long salesCount, Instant createdAt) {
        this.brand = brand;
        this.name = name;
        this.category = category;
        this.description = description;
        this.listPrice = listPrice;
        this.discountRate = discountRate;
        this.salePrice = Math.toIntExact((long) listPrice * (100 - discountRate) / 100 / 10 * 10);
        this.colorHex = colorHex;
        this.salesCount = salesCount;
        this.createdAt = createdAt;
    }

    public void addOption(String size, int stock) {
        options.add(new ProductOption(this, size, stock));
    }
}
