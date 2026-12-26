package com.gyeol.shop.review;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;

/** 별점이 같으면 최신 리뷰가 앞섭니다. */
@Getter
@RequiredArgsConstructor
public enum ReviewSort {
    NEWEST(Sort.by(Sort.Direction.DESC, "id")),
    RATING_DESC(Sort.by(Sort.Direction.DESC, "rating", "id")),
    RATING_ASC(Sort.by("rating").and(Sort.by(Sort.Direction.DESC, "id")));

    private final Sort sort;
}
