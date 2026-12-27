package com.gyeol.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.gyeol.shop.cart.CartService;
import com.gyeol.shop.cart.CartService.CartLine;
import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.member.MemberService;
import com.gyeol.shop.order.OrderService;
import com.gyeol.shop.order.OrderStatus;
import com.gyeol.shop.order.ReturnReason;
import com.gyeol.shop.order.ReturnService;
import com.gyeol.shop.product.AdminProductService;
import com.gyeol.shop.product.AdminProductService.NewOption;
import com.gyeol.shop.product.AdminProductService.ProductForm;
import com.gyeol.shop.product.LimitedRelease;
import com.gyeol.shop.product.SubCategory;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class LimitedReleaseTests {

    private static final Instant OPENED = Instant.now().minus(Duration.ofHours(1));
    private static final Instant TOMORROW = Instant.now().plus(Duration.ofDays(1));

    @Autowired MockMvc mvc;
    @Autowired MemberService memberService;
    @Autowired AdminProductService productService;
    @Autowired CartService cartService;
    @Autowired OrderService orderService;
    @Autowired TestShipping shipping;
    @Autowired ReturnService returnService;

    @Test
    void 관리자만_발매_조건을_정하고_없앤다() throws Exception {
        LoginMember admin = admin();
        Long id = product(null, 5);
        String url = "/api/admin/products/" + id + "/release";
        String body = "{\"opensAt\":\"%s\",\"limitPerMember\":2}".formatted(TOMORROW);

        mvc.perform(json(put(url), member(), body)).andExpect(status().isForbidden());
        mvc.perform(json(put(url), admin, "{\"limitPerMember\":2}")).andExpect(status().isBadRequest());
        mvc.perform(json(put(url), admin, "{\"opensAt\":\"%s\"}".formatted(TOMORROW))).andExpect(status().isBadRequest());
        mvc.perform(json(put(url), admin, body.replace(":2}", ":0}"))).andExpect(status().isBadRequest());
        mvc.perform(json(put("/api/admin/products/999999/release"), admin, body)).andExpect(status().isNotFound());
        mvc.perform(json(put(url), admin, body)).andExpect(status().isNoContent());
        mvc.perform(get("/api/products/" + id))
                .andExpect(jsonPath("$.product.release.opened").value(false))
                .andExpect(jsonPath("$.product.release.limitPerMember").value(2));

        mvc.perform(json(delete(url), admin, "")).andExpect(status().isNoContent());
        mvc.perform(get("/api/products/" + id)).andExpect(jsonPath("$.product.release").isEmpty());
    }

    @Test
    void 등록할_때_정하면_처음부터_발매_전이다() throws Exception {
        String response = mvc.perform(json(post("/api/admin/products"), admin(), """
                        {"product":{"brand":"소금창고","name":"발매 상품","subCategory":"TSHIRT","description":"설명",
                         "listPrice":10000,"discountRate":0,"colorHex":"#000000"},
                         "options":[{"size":"M","stock":3}],"release":{"opensAt":"%s","limitPerMember":1}}
                        """.formatted(TOMORROW)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Long id = Long.valueOf(response.replaceAll("\\D", ""));

        assertThat(productService.get(id).product().release().opened()).isFalse();
        LoginMember buyer = member();
        assertThatThrownBy(() -> add(buyer, id, 0, 1)).isInstanceOf(ApiException.class).hasMessageContaining("아직");
    }

    @Test
    void 이미_담아_둔_상품도_발매_전에는_주문할_수_없다() {
        LoginMember buyer = member();
        Long id = product(null, 5);
        Long itemId = add(buyer, id, 0, 1);

        productService.changeRelease(id, new LimitedRelease(TOMORROW, 2));
        assertThat(cartService.list(buyer.getId()).getFirst().release().opened()).isFalse();
        assertThatThrownBy(() -> order(buyer, itemId)).isInstanceOf(ApiException.class).hasMessageContaining("아직");
        assertThat(stock(id, 0)).isEqualTo(5);

        productService.changeRelease(id, new LimitedRelease(OPENED, 2));
        order(buyer, itemId);
        assertThat(stock(id, 0)).isEqualTo(4);
    }

    @Test
    void 사이즈를_합쳐_제한하고_다른_회원은_따로_센다() {
        LoginMember buyer = member();
        Long id = product(new LimitedRelease(OPENED, 2), 5, 5);
        assertThatThrownBy(() -> add(buyer, id, 0, 3)).isInstanceOf(ApiException.class).hasMessageContaining("2개까지");

        Long two = add(buyer, id, 0, 2);
        Long one = add(buyer, id, 1, 1);
        assertThatThrownBy(() -> order(buyer, two, one)).isInstanceOf(ApiException.class).hasMessageContaining("2개까지");
        order(buyer, two);
        assertThatThrownBy(() -> order(buyer, one)).isInstanceOf(ApiException.class).hasMessageContaining("이미 산 수량: 2개");

        LoginMember other = member();
        order(other, add(other, id, 0, 2));
        assertThat(stock(id, 0)).isEqualTo(1);
        assertThat(stock(id, 1)).isEqualTo(5);
    }

    @Test
    void 취소하거나_반품이_완료된_수량은_다시_살_수_있다() {
        LoginMember buyer = member();
        Long id = product(new LimitedRelease(OPENED, 1), 5);
        orderService.cancel(buyer.getId(), order(buyer, add(buyer, id, 0, 1)));

        Long orderId = order(buyer, add(buyer, id, 0, 1));
        for (var next : List.of(OrderStatus.PREPARING, OrderStatus.SHIPPING, OrderStatus.DELIVERED)) {
            shipping.changeStatus(orderId, next);
        }
        Long orderItemId = orderService.get(buyer.getId(), orderId).items().getFirst().id();
        Long returnId = returnService.request(buyer.getId(), orderId, orderItemId, 1, ReturnReason.SIZE, null, null);
        Long again = add(buyer, id, 0, 1);
        assertThatThrownBy(() -> order(buyer, again)).isInstanceOf(ApiException.class);
        returnService.complete(returnId);
        order(buyer, again);
    }

    @Test
    void 발매_전에_산_수량은_세지_않는다() {
        LoginMember buyer = member();
        Long id = product(null, 5);
        order(buyer, add(buyer, id, 0, 3));

        productService.changeRelease(id, new LimitedRelease(Instant.now(), 1));
        order(buyer, add(buyer, id, 0, 1));
        Long more = add(buyer, id, 0, 1);
        assertThatThrownBy(() -> order(buyer, more)).isInstanceOf(ApiException.class).hasMessageContaining("이미 산 수량: 1개");
    }

    @Test
    void 담은_뒤에_제한이_줄어도_수량을_줄일_수_있다() {
        LoginMember buyer = member();
        Long id = product(null, 9);
        Long itemId = add(buyer, id, 0, 5);
        productService.changeRelease(id, new LimitedRelease(OPENED, 2));

        cartService.changeQuantity(buyer.getId(), itemId, 4);
        assertThatThrownBy(() -> cartService.changeQuantity(buyer.getId(), itemId, 5)).isInstanceOf(ApiException.class);
    }

    /** 사이즈마다 재고 행이 달라서, 재고 잠금만으로는 막지 못하는 경우입니다. */
    @Test
    void 한_회원이_여러_사이즈를_동시에_주문해도_제한을_넘지_않는다() throws Exception {
        LoginMember buyer = member();
        Long id = product(new LimitedRelease(OPENED, 2), 5, 5, 5, 5, 5, 5);
        List<Callable<Long>> tasks = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            Long itemId = add(buyer, id, i, 1);
            tasks.add(() -> order(buyer, itemId));
        }
        assertThat(successes(tasks)).isEqualTo(2);
        assertThat(orderService.list(buyer.getId())).hasSize(2);
        assertThat(productService.get(id).options().stream().mapToInt(o -> o.stock()).sum()).isEqualTo(28);
    }

    @Test
    void 여러_회원이_동시에_주문해도_재고만큼만_팔린다() throws Exception {
        Long id = product(new LimitedRelease(OPENED, 1), 3, 3);
        List<Callable<Long>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            LoginMember buyer = member();
            Long itemId = add(buyer, id, i % 2, 1);
            tasks.add(() -> order(buyer, itemId));
        }
        assertThat(successes(tasks)).isEqualTo(6);
        assertThat(stock(id, 0) + stock(id, 1)).isZero();
    }

    /** 동시에 실행하고 성공한 수를 셉니다. ApiException이 아닌 오류는 테스트 실패로 처리합니다. */
    private static int successes(List<Callable<Long>> tasks) throws Exception {
        var start = new CyclicBarrier(tasks.size());
        try (var pool = Executors.newFixedThreadPool(tasks.size())) {
            var futures = tasks.stream().map(task -> pool.submit(() -> {
                start.await();
                try {
                    task.call();
                    return 1;
                } catch (ApiException e) {
                    return 0;
                }
            })).toList();
            int sum = 0;
            for (var future : futures) {
                sum += future.get();
            }
            return sum;
        }
    }

    /** 장바구니에 담고 장바구니 상품 번호를 돌려줍니다. */
    private Long add(LoginMember buyer, Long productId, int option, int quantity) {
        var target = productService.get(productId).options().get(option);
        cartService.add(buyer.getId(), target.id(), quantity);
        return cartService.list(buyer.getId()).stream()
                .filter(line -> line.productId().equals(productId) && line.size().equals(target.size()))
                .map(CartLine::id).findFirst().orElseThrow();
    }

    private Long order(LoginMember buyer, Long... itemIds) {
        return orderService.place(buyer.getId(), Set.of(itemIds), "테스터", "010-0000-0000", "서울시 테스트로 1", null, 0, null);
    }

    private Long product(LimitedRelease release, int... stocks) {
        List<NewOption> options = new ArrayList<>();
        for (int stock : stocks) {
            options.add(new NewOption("S" + options.size(), stock));
        }
        return productService.create(new ProductForm("소금창고", "발매-" + UUID.randomUUID(), SubCategory.TSHIRT, "설명",
                10000, 0, "#000000"), options, release);
    }

    private int stock(Long productId, int option) {
        return productService.get(productId).options().get(option).stock();
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, LoginMember member,
                                                      String body) {
        return request.with(user(member)).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body);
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
