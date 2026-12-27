package com.gyeol.shop;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.gyeol.shop.product.*;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ProductFilterTests {

    @Autowired MockMvc mvc;
    @Autowired BrandRepository brandRepository;
    @Autowired ProductRepository productRepository;

    /** 다른 상품과 섞이지 않게 이 이름으로 검색해서 확인합니다. */
    private String key;
    private Brand first;
    private Brand second;

    @BeforeEach
    void 상품을_준비한다() {
        key = UUID.randomUUID().toString().substring(0, 8);
        first = brandRepository.save(new Brand("가-" + key));
        second = brandRepository.save(new Brand("나-" + key));
        product(first, "셔츠", SubCategory.SHIRT, 10000, "L", 3, "S", 0);
        product(first, "바지", SubCategory.DENIM, 30000, "30", 1, "28", 2);
        product(second, "니트", SubCategory.KNIT, 50000, "S", 4, "XL", 1);
        Product hidden = product(second, "숨긴 상품", SubCategory.TOTE_BAG, 90000, "FREE", 9, "MINI", 9);
        hidden.setOnSale(false);
        productRepository.save(hidden);
    }

    @Test
    void 브랜드를_여러_개_고를_수_있다() throws Exception {
        expectNames("셔츠", "바지").search("brandId", first.getId().toString());
        expectNames("셔츠", "바지", "니트").search("brandId", first.getId().toString(), "brandId", second.getId().toString());
    }

    @Test
    void 가격은_할인된_판매가로_양_끝을_포함해_찾는다() throws Exception {
        expectNames("바지", "니트").search("minPrice", "30000");
        expectNames("셔츠", "바지").search("maxPrice", "30000");
        expectNames("바지").search("minPrice", "30000", "maxPrice", "30000");
        mvc.perform(get("/api/products").param("minPrice", "2").param("maxPrice", "1"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/products").param("minPrice", "-1")).andExpect(status().isBadRequest());
    }

    @Test
    void 사이즈는_재고가_있는_상품만_찾는다() throws Exception {
        expectNames("니트").search("sizes", "S");
        expectNames("셔츠", "니트").search("sizes", "S", "sizes", "L");
        expectNames().search("sizes", "FREE");
    }

    @Test
    void 쉼표가_든_사이즈도_나누지_않고_찾는다() throws Exception {
        product(second, "가디건", SubCategory.KNIT, 20000, "S,M", 1, "L", 0);
        expectNames("가디건").search("sizes", "S,M");
        expectNames("가디건", "니트").search("sizes", "S,M", "sizes", "S");
        expectNames("셔츠", "바지", "니트", "가디건").search("sizes", "");
    }

    @Test
    void 필터를_함께_쓰면_모두_맞는_상품만_찾는다() throws Exception {
        expectNames("셔츠").search("brandId", first.getId().toString(), "sizes", "L", "sizes", "S",
                "category", "TOP", "maxPrice", "20000");
    }

    @Test
    void 하위_분류로_찾고_필터_항목도_좁힌다() throws Exception {
        expectNames("셔츠", "니트").search("category", "TOP");
        expectNames("니트").search("category", "TOP", "subCategory", "KNIT");
        expectNames("니트").search("subCategory", "KNIT");
        expectNames().search("category", "PANTS", "subCategory", "KNIT");
        mvc.perform(get("/api/products").param("subCategory", "NOPE")).andExpect(status().isBadRequest());

        // 고른 하위 분류와 상관없이 옮겨 갈 수 있는 하위 분류는 모두 나옵니다.
        mvc.perform(get("/api/products/filters").param("q", key).param("category", "TOP").param("subCategory", "KNIT"))
                .andExpect(jsonPath("$.subCategories", contains("SHIRT", "KNIT")))
                .andExpect(jsonPath("$.brands[*].name", contains(second.getName())))
                .andExpect(jsonPath("$.sizes", contains("S", "XL")))
                .andExpect(jsonPath("$.minPrice").value(50000));
        mvc.perform(get("/api/products/filters").param("q", key).param("category", "TOP")
                        .param("brandId", first.getId().toString()))
                .andExpect(jsonPath("$.subCategories", contains("SHIRT")));
    }

    @Test
    void 필터_항목은_판매_중이고_재고가_있는_것만_순서대로_나온다() throws Exception {
        mvc.perform(get("/api/products/filters").param("q", key)).andExpect(status().isOk())
                .andExpect(jsonPath("$.brands[*].name", contains(first.getName(), second.getName())))
                .andExpect(jsonPath("$.sizes", contains("S", "L", "XL", "28", "30")))
                .andExpect(jsonPath("$.minPrice").value(10000))
                .andExpect(jsonPath("$.maxPrice").value(50000));
        mvc.perform(get("/api/products/filters").param("q", key).param("category", "TOP")
                        .param("brandId", first.getId().toString()))
                .andExpect(jsonPath("$.sizes", contains("L")))
                .andExpect(jsonPath("$.maxPrice").value(10000));
        mvc.perform(get("/api/products/filters").param("q", "없는-" + key)).andExpect(status().isOk())
                .andExpect(jsonPath("$.brands").isEmpty())
                .andExpect(jsonPath("$.minPrice").isEmpty());
    }

    @Test
    void 필터_항목은_잠시_기억하고_목록은_바로_바뀐다() throws Exception {
        mvc.perform(get("/api/products/filters").param("q", key)).andExpect(jsonPath("$.brands.length()").value(2));
        expectNames("셔츠", "니트", "바지").search();
        Product shirt = product(first, "양말", SubCategory.TSHIRT, 5000, "S", 1, "M", 1);

        mvc.perform(get("/api/products/filters").param("q", key)).andExpect(jsonPath("$.minPrice").value(10000));
        expectNames("셔츠", "니트", "바지", shirt.getName()).search();
    }

    @Test
    void 브랜드_목록과_상세는_판매_중인_상품만_센다() throws Exception {
        mvc.perform(get("/api/brands")).andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == %d)].productCount".formatted(first.getId()), contains(2)))
                .andExpect(jsonPath("$[?(@.id == %d)].productCount".formatted(second.getId()), contains(1)));
        mvc.perform(get("/api/brands/" + second.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value(second.getName()))
                .andExpect(jsonPath("$.categories", contains("TOP")));
        mvc.perform(get("/api/brands/999999")).andExpect(status().isNotFound());
    }

    private interface Search {
        void search(String... params) throws Exception;
    }

    private Search expectNames(String... names) {
        return params -> {
            var request = get("/api/products").param("q", key);
            for (int i = 0; i < params.length; i += 2) {
                request.param(params[i], params[i + 1]);
            }
            mvc.perform(request).andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalItems").value(names.length))
                    .andExpect(jsonPath("$.items[*].name", containsInAnyOrder(names)));
        };
    }

    private Product product(Brand brand, String name, SubCategory subCategory, int salePrice,
                            String size1, int stock1, String size2, int stock2) {
        Product product = Product.builder().brand(brand).name(name).subCategory(subCategory)
                .description("테스트").listPrice(salePrice * 2).discountRate(50).colorHex("#000000")
                .createdAt(Instant.now()).build();
        product.addOption(size1, stock1);
        product.addOption(size2, stock2);
        return productRepository.save(product);
    }
}
