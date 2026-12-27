package com.gyeol.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.gyeol.shop.cart.CartService;
import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.member.MemberService;
import com.gyeol.shop.order.OrderService;
import com.gyeol.shop.product.AdminProductService;
import com.gyeol.shop.product.AdminProductService.NewOption;
import com.gyeol.shop.product.AdminProductService.ProductForm;
import com.gyeol.shop.product.SubCategory;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** 결제창과 겹치는 경우는 PaymentTests, 희망 가격 알림은 PriceAlertTests에서 확인합니다. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class TimeSaleTests {

    private static final Instant NOW = Instant.now();
    private static final Instant TOMORROW = NOW.plus(Duration.ofDays(1));

    @Autowired MockMvc mvc;
    @Autowired MemberService memberService;
    @Autowired AdminProductService productService;
    @Autowired CartService cartService;
    @Autowired OrderService orderService;
    @Autowired JdbcTemplate jdbc;

    /** 검색으로 이 테스트의 상품만 찾습니다. */
    private final String key = UUID.randomUUID().toString().substring(0, 8);

    @Test
    void 관리자만_타임세일을_정하고_없앤다() throws Exception {
        LoginMember admin = admin();
        Long id = product("셔츠", 100_000, 10);
        String url = "/api/admin/products/" + id + "/time-sale";

        mvc.perform(json(put(url), member(), body(30, NOW, TOMORROW))).andExpect(status().isForbidden());
        mvc.perform(json(put(url), admin, body(0, NOW, TOMORROW))).andExpect(status().isBadRequest());
        mvc.perform(json(put(url), admin, body(91, NOW, TOMORROW))).andExpect(status().isBadRequest());
        mvc.perform(json(put(url), admin, "{\"discountRate\":30}")).andExpect(status().isBadRequest());
        mvc.perform(json(put(url), admin, body(30, TOMORROW, TOMORROW))).andExpect(status().isBadRequest());
        mvc.perform(json(put(url), admin, body(30, NOW.minusSeconds(60), NOW.minusSeconds(30))))
                .andExpect(status().isBadRequest());
        mvc.perform(json(put(url), admin, body(10, NOW, TOMORROW))).andExpect(status().isConflict());
        mvc.perform(json(put("/api/admin/products/999999/time-sale"), admin, body(30, NOW, TOMORROW)))
                .andExpect(status().isNotFound());

        mvc.perform(json(put(url), admin, body(30, NOW, TOMORROW))).andExpect(status().isNoContent());
        detail(id).andExpect(jsonPath("$.product.salePrice").value(70_000))
                .andExpect(jsonPath("$.product.discountRate").value(30))
                .andExpect(jsonPath("$.product.timeSale.endsAt").exists());
        mvc.perform(get("/api/admin/products/" + id).with(user(admin)))
                .andExpect(jsonPath("$.regularDiscountRate").value(10))
                .andExpect(jsonPath("$.timeSale.active").value(true))
                .andExpect(jsonPath("$.timeSale.price").value(70_000));

        mvc.perform(json(delete(url), admin, "")).andExpect(status().isNoContent());
        detail(id).andExpect(jsonPath("$.product.salePrice").value(90_000))
                .andExpect(jsonPath("$.product.timeSale").isEmpty());
    }

    @Test
    void 시각이_되면_가격이_바뀌고_끝나면_돌아온다() throws Exception {
        Long id = product("셔츠", 100_000, 10);
        productService.changeTimeSale(id, 40, TOMORROW, TOMORROW.plusSeconds(60));
        detail(id).andExpect(jsonPath("$.product.salePrice").value(90_000))
                .andExpect(jsonPath("$.product.timeSale").isEmpty());

        // 값을 바꾸는 작업 없이 시각만 지나갑니다.
        Instant startsAt = Instant.now().plusMillis(1500);
        productService.changeTimeSale(id, 40, startsAt, startsAt.plusMillis(1500));
        assertThat(price(id)).isEqualTo(90_000);
        Thread.sleep(Duration.between(Instant.now(), startsAt.plusMillis(300)));
        assertThat(price(id)).isEqualTo(60_000);
        Thread.sleep(Duration.between(Instant.now(), startsAt.plusMillis(1600)));
        assertThat(price(id)).isEqualTo(90_000);
    }

    @Test
    void 목록은_세일_가격으로_거르고_정렬한다() throws Exception {
        Long shirt = product("셔츠", 100_000, 0);
        Long knit = product("니트", 60_000, 0);
        Long coat = product("코트", 80_000, 0);
        productService.changeTimeSale(shirt, 50, NOW, TOMORROW);
        productService.changeTimeSale(coat, 50, TOMORROW, TOMORROW.plusSeconds(60));

        search("sort", "PRICE_ASC").andExpect(jsonPath("$.items[*].id", contains(ids(shirt, knit, coat))));
        search("sort", "PRICE_DESC").andExpect(jsonPath("$.items[*].id", contains(ids(coat, knit, shirt))));
        search("maxPrice", "50000").andExpect(jsonPath("$.items[*].id", contains(ids(shirt))))
                .andExpect(jsonPath("$.totalItems").value(1));
        search("minPrice", "80000").andExpect(jsonPath("$.items[*].id", contains(ids(coat))));
        mvc.perform(get("/api/products/filters").param("q", key))
                .andExpect(jsonPath("$.minPrice").value(50_000)).andExpect(jsonPath("$.maxPrice").value(80_000));
    }

    @Test
    void 세일_중인_상품만_모아_먼저_끝나는_순서로_본다() throws Exception {
        Long later = product("셔츠", 100_000, 0);
        Long sooner = product("니트", 60_000, 0);
        Long before = product("코트", 80_000, 0);
        Long ended = product("바지", 70_000, 0);
        Long stopped = product("치마", 90_000, 0);
        product("가방", 50_000, 30);
        productService.changeTimeSale(later, 50, NOW, TOMORROW.plusSeconds(60));
        productService.changeTimeSale(sooner, 50, NOW, TOMORROW);
        productService.changeTimeSale(before, 50, TOMORROW, TOMORROW.plusSeconds(60));
        productService.changeTimeSale(ended, 50, NOW, TOMORROW);
        end(ended);
        productService.changeTimeSale(stopped, 50, NOW, TOMORROW);
        jdbc.update("update product set on_sale = false where id = ?", stopped);

        mvc.perform(get("/api/products").param("q", key).param("timeSale", "true").param("sort", "ENDING_SOON"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].id", contains(ids(sooner, later))))
                .andExpect(jsonPath("$.totalItems").value(2));
        mvc.perform(get("/api/products/filters").param("q", key).param("timeSale", "true"))
                .andExpect(jsonPath("$.minPrice").value(30_000)).andExpect(jsonPath("$.maxPrice").value(50_000));
        // 세일이 아닌 상품까지 이 순서로 보면 시작하지 않은 세일이 드러납니다.
        mvc.perform(get("/api/products").param("sort", "ENDING_SOON")).andExpect(status().isBadRequest());
    }

    @Test
    void 장바구니와_주문도_그때의_가격이고_주문한_가격은_남는다() {
        LoginMember buyer = member();
        Long id = product("셔츠", 100_000, 0);
        cartService.add(buyer.getId(), productService.get(id).options().getFirst().id(), 2);
        assertThat(cartService.list(buyer.getId()).getFirst().unitPrice()).isEqualTo(100_000);

        productService.changeTimeSale(id, 30, NOW, TOMORROW);
        var line = cartService.list(buyer.getId()).getFirst();
        assertThat(line.unitPrice()).isEqualTo(70_000);
        assertThat(line.timeSale().endsAt()).isCloseTo(TOMORROW, within(1, ChronoUnit.MILLIS));

        // 세일 가격을 보던 장바구니에서 세일이 끝난 뒤에 주문하면 막습니다.
        end(id);
        assertThatThrownBy(() -> order(buyer, line.id(), 140_000L))
                .isInstanceOf(ApiException.class).hasMessageContaining("가격이 바뀌었습니다");

        productService.changeTimeSale(id, 30, NOW, TOMORROW);
        order(buyer, line.id(), 140_000L);
        end(id);
        assertThat(orderService.list(buyer.getId()).getFirst().totalPrice()).isEqualTo(140_000);
        assertThat(orderService.list(buyer.getId()).getFirst().items().getFirst().unitPrice()).isEqualTo(70_000);
    }

    @Test
    void 세일_중에_상품을_고치면_세일_가격도_따라_바뀐다() {
        Long id = product("셔츠", 100_000, 10);
        productService.changeTimeSale(id, 30, NOW, TOMORROW);
        productService.edit(id, form("셔츠", 50_000, 20));
        assertThat(price(id)).isEqualTo(35_000);

        assertThatThrownBy(() -> productService.edit(id, form("셔츠", 50_000, 30)))
                .isInstanceOf(ApiException.class).hasMessageContaining("평소 판매가");
        end(id);
        productService.edit(id, form("셔츠", 50_000, 30));
        assertThat(price(id)).isEqualTo(35_000);
        assertThat(productService.get(id).timeSale().ended()).isTrue();
    }

    private void end(Long id) {
        jdbc.update("update product set time_sale_ends_at = utc_timestamp(6) where id = ?", id);
    }

    private int price(Long id) {
        return productService.get(id).product().salePrice();
    }

    private ResultActions detail(Long id) throws Exception {
        return mvc.perform(get("/api/products/" + id)).andExpect(status().isOk());
    }

    private ResultActions search(String name, String value) throws Exception {
        return mvc.perform(get("/api/products").param("q", key).param(name, value)).andExpect(status().isOk());
    }

    private static Integer[] ids(Long... ids) {
        return Arrays.stream(ids).map(Long::intValue).toArray(Integer[]::new);
    }

    private void order(LoginMember buyer, Long itemId, Long expectedPrice) {
        orderService.place(buyer.getId(), Set.of(itemId), "테스터", "010-0000-0000", "서울시 테스트로 1", null, 0,
                expectedPrice);
    }

    private Long product(String name, int listPrice, int discountRate) {
        return productService.create(form(name, listPrice, discountRate), List.of(new NewOption("M", 9)));
    }

    private ProductForm form(String name, int listPrice, int discountRate) {
        return new ProductForm("소금창고", name + " " + key, SubCategory.TSHIRT, "설명", listPrice, discountRate, "#000000");
    }

    private static String body(int rate, Instant startsAt, Instant endsAt) {
        return "{\"discountRate\":%d,\"startsAt\":\"%s\",\"endsAt\":\"%s\"}".formatted(rate, startsAt, endsAt);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, LoginMember member, String body) {
        return request.with(csrf()).with(user(member)).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private LoginMember member() {
        String email = UUID.randomUUID() + "@example.com";
        memberService.signUp(email, "test-pass-1", "테스터");
        return memberService.loadUserByUsername(email);
    }

    private LoginMember admin() {
        String email = UUID.randomUUID() + "@example.com";
        memberService.createAdmin(email, "test-pass-1");
        return memberService.loadUserByUsername(email);
    }
}
