package com.gyeol.shop.product;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;

@Getter
@RequiredArgsConstructor
public enum ProductSort {
    POPULAR(Sort.by(Sort.Direction.DESC, "salesCount")),
    NEWEST(Sort.by(Sort.Direction.DESC, "createdAt")),
    PRICE_ASC(Sort.by("salePrice")),
    PRICE_DESC(Sort.by(Sort.Direction.DESC, "salePrice"));

    private final Sort sort;
}
