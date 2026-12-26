package com.gyeol.shop.review;

import jakarta.persistence.*;
import lombok.*;

/** 리뷰와 사진(Image)을 잇습니다. 올린 순서대로 보입니다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReviewImage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "review_id")
    private Review review;

    @Column(nullable = false, unique = true, columnDefinition = "char(36)")
    private String imageId;

    ReviewImage(Review review, String imageId) {
        this.review = review;
        this.imageId = imageId;
    }
}
