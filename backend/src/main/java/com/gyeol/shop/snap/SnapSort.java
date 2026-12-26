package com.gyeol.shop.snap;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;

/** 좋아요 수가 같으면 최신 스냅이 앞섭니다. */
@Getter
@RequiredArgsConstructor
public enum SnapSort {
    NEWEST(Sort.by(Sort.Direction.DESC, "id")),
    POPULAR(Sort.by(Sort.Direction.DESC, "likeCount", "id"));

    private final Sort sort;
}
