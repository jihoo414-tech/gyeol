package com.gyeol.shop.review;

import com.gyeol.shop.member.Member;
import com.gyeol.shop.product.Product;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import lombok.*;

/** 한 회원이 상품마다 하나씩 쓸 수 있습니다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"product_id", "member_id"}),
        indexes = @Index(name = "idx_review_product_rating", columnList = "product_id, rating"))
public class Review {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id")
    private Product product;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id")
    private Member member;

    @Column(nullable = false)
    private int rating;

    @Column(nullable = false, length = 1000)
    private String content;

    @Column(nullable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "review", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<ReviewImage> images = new ArrayList<>();

    public Review(Product product, Member member, int rating, String content) {
        this.product = product;
        this.member = member;
        this.createdAt = Instant.now();
        edit(rating, content);
    }

    public void edit(int rating, String content) {
        this.rating = rating;
        this.content = content.strip();
    }

    void addImage(String imageId) {
        images.add(new ReviewImage(this, imageId));
    }
}
