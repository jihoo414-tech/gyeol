package com.gyeol.shop.product;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.JpaSort;

@Getter
@RequiredArgsConstructor
public enum ProductSort {
    POPULAR(Sort.by(Sort.Direction.DESC, "salesCount")),
    NEWEST(Sort.by(Sort.Direction.DESC, "createdAt")),
    PRICE_ASC(JpaSort.unsafe(TimeSale.PRICE_AT_NOW)),
    PRICE_DESC(JpaSort.unsafe(Sort.Direction.DESC, TimeSale.PRICE_AT_NOW)),
    /** 세일이 끝나는 순서. 타임세일 중인 상품만 볼 때 씁니다. */
    ENDING_SOON(Sort.by("timeSale.endsAt"));

    private final Sort sort;
}
