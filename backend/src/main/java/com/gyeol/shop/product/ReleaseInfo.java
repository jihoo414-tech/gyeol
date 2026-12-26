package com.gyeol.shop.product;

import java.time.Instant;

/** 화면에 보내는 한정 발매 정보. opened는 응답을 만든 시각에 판매를 시작했는지입니다. */
public record ReleaseInfo(Instant opensAt, int limitPerMember, boolean opened) {

    /** 일반 상품이면 null입니다. */
    public static ReleaseInfo from(Product product) {
        LimitedRelease release = product.getRelease();
        return release == null ? null
                : new ReleaseInfo(release.opensAt(), release.limitPerMember(), release.isOpenedAt(Instant.now()));
    }
}
