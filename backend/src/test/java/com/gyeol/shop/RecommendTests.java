package com.gyeol.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.gyeol.shop.cart.CartService;
import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.member.MemberService;
import com.gyeol.shop.order.OrderService;
import com.gyeol.shop.product.*;
import com.gyeol.shop.recommend.RecommendRepository;
import com.gyeol.shop.wish.WishService;
import java.time.Instant;
import java.util.Collections;
import java.util.Set;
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
    @Autowired MemberService memberService;
    @Autowired WishService wishService;
    @Autowired CartService cartService;
    @Autowired OrderService orderService;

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
                brand.getId(), PRICE, Instant.now(), Limit.of(1000)))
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

    @Test
    void 추천은_찜과_구매_기록에_따라_회원마다_다르다() throws Exception {
        Brand liked = brand();
        Product wished = product(liked, SubCategory.SANDALS, 3_000_000, 5);
        Product bought = product(liked, SubCategory.SANDALS, 3_000_000, 5);
        Product boots = product(brand(), SubCategory.BOOTS, 3_000_000, 5);
        Product sameBrand = product(liked, SubCategory.SANDALS, 9_000_000, 5);
        Product nearPrice = product(brand(), SubCategory.SANDALS, 3_100_000, 5);
        Product farPrice = product(brand(), SubCategory.SANDALS, 6_000_000, 5);
        product(liked, SubCategory.SANDALS, 3_000_000, 0);
        LoginMember member = member();
        wishService.add(member.getId(), wished.getId());
        order(member, bought);

        // 찜하거나 산 상품과 품절된 상품은 빼고, 브랜드와 가격이 가까운 순서로 줍니다.
        recommended(member)
                .andExpect(jsonPath("$.interests").value(contains("SANDALS")))
                .andExpect(jsonPath("$.products[0].id").value(sameBrand.getId()))
                .andExpect(jsonPath("$.products[1].id").value(nearPrice.getId()))
                .andExpect(jsonPath("$.products[2].id").value(farPrice.getId()))
                .andExpect(jsonPath("$.products[*].id").value(not(hasItem(wished.getId().intValue()))))
                .andExpect(jsonPath("$.products[*].id").value(not(hasItem(bought.getId().intValue()))));

        LoginMember other = member();
        wishService.add(other.getId(), boots.getId());
        recommended(other).andExpect(jsonPath("$.interests").value(contains("BOOTS")));
        recommended(member()).andExpect(jsonPath("$.interests").isEmpty()).andExpect(jsonPath("$.products").isEmpty());
    }

    @Test
    void 관심이_큰_하위_분류를_앞에_두되_다른_관심도_함께_추천한다() throws Exception {
        Brand brand = brand();
        Product cardigan = product(brand, SubCategory.CARDIGAN, 1_000_000, 5);
        Product shorts = product(brand, SubCategory.SHORTS, 1_000_000, 5);
        for (int i = 0; i < 8; i++) {
            product(brand, SubCategory.CARDIGAN, 1_000_000, 5);
            product(brand, SubCategory.SHORTS, 1_000_000, 5);
        }
        LoginMember member = member();
        order(member, cardigan);

        // 구매는 3, 본 상품은 1로 세므로 여덟 자리를 6 대 2로 나눕니다.
        String body = recommended(member, shorts.getId())
                .andExpect(jsonPath("$.interests").value(contains("CARDIGAN", "SHORTS")))
                .andExpect(jsonPath("$.products.length()").value(8))
                .andExpect(jsonPath("$.products[0].subCategory").value("CARDIGAN"))
                .andReturn().getResponse().getContentAsString();
        assertThat(body.split("\"subCategory\":\"CARDIGAN\"", -1)).hasSize(7);
        assertThat(body.split("\"subCategory\":\"SHORTS\"", -1)).hasSize(3);
    }

    @Test
    void 취소한_주문은_추천에_영향을_주지_않는다() throws Exception {
        Product canceled = product(brand(), SubCategory.HOODIE, PRICE, 5);
        LoginMember member = member();
        orderService.cancel(member.getId(), order(member, canceled));

        recommended(member).andExpect(jsonPath("$.interests").isEmpty());
        // 사지 않은 것과 같으므로 다시 추천할 수 있습니다.
        Product viewed = product(brand(), SubCategory.HOODIE, PRICE, 5);
        recommended(member, viewed.getId()).andExpect(jsonPath("$.products[*].id").value(hasItem(canceled.getId().intValue())));
    }

    @Test
    void 로그인하지_않으면_본_상품으로_추천하고_본_상품은_뒤로_보낸다() throws Exception {
        Brand brand = brand();
        Product viewed = product(brand, SubCategory.CROSSBODY_BAG, PRICE, 5);
        Product fresh = product(brand(), SubCategory.CROSSBODY_BAG, 10_000, 5);

        recommended(null, viewed.getId())
                .andExpect(jsonPath("$.interests").value(contains("CROSSBODY_BAG")))
                .andExpect(jsonPath("$.products[0].id").value(fresh.getId()));
        recommended(null).andExpect(jsonPath("$.products").isEmpty());
        recommended(null, 999_999L).andExpect(jsonPath("$.products").isEmpty());
        mvc.perform(get("/api/products/recommended").param("ids", String.join(",", Collections.nCopies(21, "1"))))
                .andExpect(status().isBadRequest());
    }

    /** member가 null이면 로그인하지 않은 요청입니다. */
    private ResultActions recommended(LoginMember member, Long... ids) throws Exception {
        var request = get("/api/products/recommended")
                .param("ids", Stream.of(ids).map(String::valueOf).collect(Collectors.joining(",")));
        return mvc.perform(member == null ? request : request.with(user(member))).andExpect(status().isOk());
    }

    private ResultActions similar(Product product) throws Exception {
        return mvc.perform(get("/api/products/" + product.getId() + "/similar")).andExpect(status().isOk());
    }

    private ResultActions recent(Long... ids) throws Exception {
        return mvc.perform(get("/api/products/recent")
                .param("ids", Stream.of(ids).map(String::valueOf).collect(Collectors.joining(","))));
    }

    private LoginMember member() {
        String email = UUID.randomUUID() + "@example.com";
        memberService.signUp(email, "test-pass-1", "테스터");
        return memberService.loadUserByUsername(email);
    }

    private Long order(LoginMember member, Product product) {
        cartService.add(member.getId(), product.getOptions().getFirst().getId(), 1);
        return orderService.place(member.getId(), Set.of(cartService.list(member.getId()).getFirst().id()),
                "테스터", "010-0000-0000", "서울시 테스트로 1", null, 0, null);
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
