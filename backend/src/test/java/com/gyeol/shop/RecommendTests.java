package com.gyeol.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.gyeol.shop.product.*;
import com.gyeol.shop.recommend.RecommendRepository;
import java.time.Instant;
import java.util.Collections;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Limit;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class RecommendTests {

    /** 다른 상품과 가격이 겹치지 않게 아주 비싼 값을 씁니다. */
    private static final int PRICE = 90_000_000;

    @Autowired MockMvc mvc;
    @Autowired BrandRepository brandRepository;
    @Autowired ProductRepository productRepository;
    @Autowired RecommendRepository recommendRepository;

    @Test
    void 비슷한_상품은_하위_분류_분류_브랜드_가격_순서로_고른다() throws Exception {
        Brand brand = brand();
        Product viewed = product(brand, SubCategory.BACKPACK, PRICE, 5);
        Product otherCategory = product(brand, SubCategory.SNEAKERS, PRICE, 5);
        Product otherSub = product(brand, SubCategory.TOTE_BAG, PRICE, 5);
        Product farPrice = product(brand(), SubCategory.BACKPACK, PRICE - 200_000, 5);
        Product nearPrice = product(brand(), SubCategory.BACKPACK, PRICE + 100_000, 5);
        // 브랜드가 같으면 가격 차이가 더 커도 앞에 옵니다.
        Product sameBrand = product(brand, SubCategory.BACKPACK, PRICE - 5_000_000, 5);
        Product soldOut = product(brand, SubCategory.BACKPACK, PRICE, 0);
        Product stopped = product(brand, SubCategory.BACKPACK, PRICE, 5);
        stopped.setOnSale(false);
        productRepository.save(stopped);

        similar(viewed)
                .andExpect(jsonPath("$[0].id").value(sameBrand.getId()))
                .andExpect(jsonPath("$[1].id").value(nearPrice.getId()))
                .andExpect(jsonPath("$[2].id").value(farPrice.getId()))
                .andExpect(jsonPath("$[*].id").value(not(hasItem(viewed.getId().intValue()))))
                .andExpect(jsonPath("$[*].id").value(not(hasItem(soldOut.getId().intValue()))))
                .andExpect(jsonPath("$[*].id").value(not(hasItem(stopped.getId().intValue()))));

        // 분류가 다른 상품은 다른 테스트가 만든 가방 수에 따라 여덟 개 밖으로 밀릴 수 있어 넉넉히 찾아 확인합니다.
        assertThat(recommendRepository.findSimilar(viewed.getId(), Category.BAG, SubCategory.BACKPACK,
                brand.getId(), PRICE, Limit.of(1000)))
                .extracting(Product::getId)
                .containsSubsequence(sameBrand.getId(), nearPrice.getId(), farPrice.getId(),
                        otherSub.getId(), otherCategory.getId());

        mvc.perform(get("/api/products/" + stopped.getId() + "/similar")).andExpect(status().isNotFound());
        mvc.perform(get("/api/products/999999/similar")).andExpect(status().isNotFound());
    }

    @Test
    void 비슷한_상품은_여덟_개까지만_준다() throws Exception {
        Brand brand = brand();
        Product viewed = product(brand, SubCategory.COAT, PRICE, 5);
        for (int i = 0; i < 9; i++) {
            product(brand, SubCategory.COAT, PRICE, 5);
        }
        similar(viewed).andExpect(jsonPath("$.length()").value(8));
    }

    @Test
    void 최근_본_상품은_받은_순서대로_주고_볼_수_없는_상품은_뺀다() throws Exception {
        Product first = product(brand(), SubCategory.TSHIRT, 10_000, 5);
        Product second = product(brand(), SubCategory.TSHIRT, 10_000, 0);
        Product stopped = product(brand(), SubCategory.TSHIRT, 10_000, 5);
        stopped.setOnSale(false);
        productRepository.save(stopped);

        // 품절된 상품도 본 기록에는 남습니다.
        recent(second.getId(), stopped.getId(), 999_999L, first.getId())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id").value(contains(second.getId().intValue(), first.getId().intValue())));

        recent().andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        recent(Collections.nCopies(20, first.getId()).toArray(Long[]::new))
                .andExpect(jsonPath("$.length()").value(1));
        recent(Collections.nCopies(21, first.getId()).toArray(Long[]::new)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/products/recent").param("ids", "가")).andExpect(status().isBadRequest());
    }

    private ResultActions similar(Product product) throws Exception {
        return mvc.perform(get("/api/products/" + product.getId() + "/similar")).andExpect(status().isOk());
    }

    private ResultActions recent(Long... ids) throws Exception {
        return mvc.perform(get("/api/products/recent")
                .param("ids", Stream.of(ids).map(String::valueOf).collect(Collectors.joining(","))));
    }

    private Brand brand() {
        return brandRepository.save(new Brand("테스트-" + UUID.randomUUID().toString().substring(0, 8)));
    }

    private Product product(Brand brand, SubCategory subCategory, int price, int stock) {
        Product product = Product.builder().brand(brand).name("테스트 상품").subCategory(subCategory)
                .description("테스트").listPrice(price).discountRate(0).colorHex("#000000")
                .createdAt(Instant.now()).build();
        product.addOption("M", stock);
        return productRepository.save(product);
    }
}
