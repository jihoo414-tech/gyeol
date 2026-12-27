package com.gyeol.shop.product;

/** 상품에서 뺀 사진을 다른 곳에서 아직 쓰는지 확인합니다. 상품이 주문을 직접 알지 않도록 주문 모듈이 구현합니다. */
public interface ProductImageUsage {

    boolean isUsed(String imageId);
}
