package com.gyeol.shop.member;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** 낮은 등급부터 적습니다. 순서로 등급을 비교하므로 바꾸지 마세요. */
@Getter
@RequiredArgsConstructor
public enum MemberGrade {
    BRONZE("브론즈", 0, 1),
    SILVER("실버", 200_000, 2),
    GOLD("골드", 500_000, 3),
    PLATINUM("플래티넘", 1_000_000, 5);

    private final String label;

    /** 이 등급이 되는 구매 금액(원) */
    private final long minPurchasePrice;

    /** 결제 금액에서 적립하는 비율(%) */
    private final int pointRate;

    public static MemberGrade of(long purchasePrice) {
        MemberGrade result = BRONZE;
        for (MemberGrade grade : values()) {
            if (purchasePrice >= grade.minPurchasePrice) {
                result = grade;
            }
        }
        return result;
    }

    public boolean isAtLeast(MemberGrade other) {
        return compareTo(other) >= 0;
    }
}
