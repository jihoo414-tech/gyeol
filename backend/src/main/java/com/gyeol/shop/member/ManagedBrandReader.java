package com.gyeol.shop.member;

import java.util.Optional;

/** 회원이 맡은 브랜드. 브랜드는 상품 모듈에 있고 상품이 회원을 참조할 수 있으므로, 순환하지 않게 담당자 모듈이 구현합니다. */
public interface ManagedBrandReader {

    record ManagedBrand(Long id, String name) {
    }

    /** 브랜드 담당자가 아니면 비어 있습니다. */
    Optional<ManagedBrand> managedBrand(Long memberId);
}
