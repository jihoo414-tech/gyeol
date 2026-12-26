package com.gyeol.shop.product;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.time.Instant;

/** 한정 발매 조건. opensAt부터 팔고, 그때부터 한 회원이 사이즈를 합쳐 limitPerMember개까지 살 수 있습니다. */
@Embeddable
public record LimitedRelease(@Column(name = "release_opens_at") Instant opensAt,
                             @Column(name = "release_limit") Integer limitPerMember) {

    public boolean isOpenedAt(Instant time) {
        return !time.isBefore(opensAt);
    }
}
