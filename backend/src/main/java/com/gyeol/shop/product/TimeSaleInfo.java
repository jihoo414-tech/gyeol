package com.gyeol.shop.product;

import java.time.Instant;

/** 고객 화면에 보내는 진행 중인 타임세일. 할인율과 가격은 상품의 것이 이미 세일 값입니다. */
public record TimeSaleInfo(Instant endsAt) {

    /** 세일 중이 아니면 null입니다. 시작하지 않은 세일은 미리 알리지 않습니다. */
    public static TimeSaleInfo at(Product product, Instant now) {
        return product.isTimeSaleAt(now) ? new TimeSaleInfo(product.getTimeSale().endsAt()) : null;
    }
}
