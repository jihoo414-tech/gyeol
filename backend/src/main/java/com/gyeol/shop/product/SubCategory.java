package com.gyeol.shop.product;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Category 아래의 하위 분류. 화면에는 여기 적힌 순서대로 나옵니다. 값을 추가하면 product.sub_category 열도 함께 바꿉니다. */
@Getter
@RequiredArgsConstructor
public enum SubCategory {
    TSHIRT(Category.TOP), SHIRT(Category.TOP), KNIT(Category.TOP), SWEATSHIRT(Category.TOP),
    HOODIE(Category.TOP), TOP_ETC(Category.TOP),
    JACKET(Category.OUTER), COAT(Category.OUTER), PADDING(Category.OUTER), CARDIGAN(Category.OUTER),
    OUTER_ETC(Category.OUTER),
    DENIM(Category.PANTS), SLACKS(Category.PANTS), COTTON_PANTS(Category.PANTS), CARGO_PANTS(Category.PANTS),
    TRAINING_PANTS(Category.PANTS), SHORTS(Category.PANTS), PANTS_ETC(Category.PANTS),
    SNEAKERS(Category.SHOES), DRESS_SHOES(Category.SHOES), BOOTS(Category.SHOES),
    OUTDOOR_SHOES(Category.SHOES), SANDALS(Category.SHOES), SHOES_ETC(Category.SHOES),
    TOTE_BAG(Category.BAG), BACKPACK(Category.BAG), SHOULDER_BAG(Category.BAG), CROSSBODY_BAG(Category.BAG),
    BAG_ETC(Category.BAG);

    private final Category category;
}
