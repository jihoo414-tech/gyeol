package com.gyeol.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.gyeol.shop.cart.CartService;
import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.coupon.CouponRepository;
import com.gyeol.shop.coupon.CouponService;
import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.member.MemberService;
import com.gyeol.shop.member.Role;
import com.gyeol.shop.order.OrderService;
import com.gyeol.shop.order.OrderStatus;
import com.gyeol.shop.product.AdminProductService;
import com.gyeol.shop.product.AdminProductService.NewOption;
import com.gyeol.shop.product.AdminProductService.ProductForm;
import com.gyeol.shop.product.ProductRepository;
import com.gyeol.shop.product.SubCategory;
import com.gyeol.shop.review.ReviewService;
import com.gyeol.shop.wish.WishService;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class AdminTests {

    @Autowired MockMvc mvc;
    @Autowired MemberService memberService;
    @Autowired AdminProductService productService;
    @Autowired CartService cartService;
    @Autowired OrderService orderService;
    @Autowired TestShipping shipping;
    @Autowired CouponService couponService;
    @Autowired CouponRepository couponRepository;
    @Autowired ReviewService reviewService;
    @Autowired WishService wishService;
    @Autowired ProductRepository productRepository;
    @Autowired TransactionTemplate transaction;

    @Test
    void 관리자만_관리_API를_쓴다() throws Exception {
        mvc.perform(get("/api/admin/products")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/products").with(user(member()))).andExpect(status().isForbidden());
        mvc.perform(json(post("/api/admin/products"), member(), "{}")).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/products").with(user(admin()))).andExpect(status().isOk());
    }

    @Test
    void 이미_가입한_회원은_관리자로_올리지_않는다() {
        String email = email();
        memberService.signUp(email, "test-pass-1", "테스터");
        memberService.createAdmin(email, "other-pass-1");
        assertThat(memberService.loadUserByUsername(email).getRole()).isEqualTo(Role.USER);
    }

    @Test
    void 상품을_등록하고_고친다() throws Exception {
        LoginMember admin = admin();
        String name = "신상품-" + UUID.randomUUID();
        String info = """
                {"brand":"소금창고","name":"%s","subCategory":"TSHIRT","description":"설명","listPrice":20000,\
                "discountRate":%d,"colorHex":"#aabbcc"}""";
        String options = "[{\"size\":\"S\",\"stock\":3},{\"size\":\"%s\",\"stock\":0}]";

        mvc.perform(json(post("/api/admin/products"), admin,
                "{\"product\":" + info.formatted(name, 10) + ",\"options\":" + options.formatted("s") + "}"))
                .andExpect(status().isConflict());
        mvc.perform(json(post("/api/admin/products"), admin,
                "{\"product\":" + info.formatted(name, 10) + ",\"options\":" + options.formatted("Ｓ") + "}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value("같은 사이즈가 이미 있습니다."));
        mvc.perform(json(post("/api/admin/products"), admin,
                "{\"product\":" + info.formatted(name, 91) + ",\"options\":" + options.formatted("M") + "}"))
                .andExpect(status().isBadRequest());
        mvc.perform(json(post("/api/admin/products"), admin,
                "{\"product\":" + info.formatted(name, 10) + ",\"options\":[]}")).andExpect(status().isBadRequest());
        mvc.perform(json(post("/api/admin/products"), admin,
                "{\"product\":" + info.formatted(name, 10) + ",\"options\":" + options.formatted("M") + "}"))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/products").param("q", name))
                .andExpect(jsonPath("$.items[0].salePrice").value(18000));
        Long id = productService.list(null, name, 0).items().getFirst().product().id();
        mvc.perform(json(put("/api/admin/products/" + id), admin, info.formatted(name, 50)))
                .andExpect(status().isNoContent());
        // 10원 미만은 버리므로 정가가 낮으면 할인한 판매가가 0원이 됩니다.
        mvc.perform(json(put("/api/admin/products/" + id), admin,
                info.formatted(name, 90).replace("20000", "50"))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/products/" + id)).andExpect(jsonPath("$.product.salePrice").value(10000))
                .andExpect(jsonPath("$.product.category").value("TOP"));
        mvc.perform(json(put("/api/admin/products/" + id), admin, info.formatted(name, 50).replace("TSHIRT", "COAT")))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/products/" + id)).andExpect(jsonPath("$.product.subCategory").value("COAT"))
                .andExpect(jsonPath("$.product.category").value("OUTER"));

        mvc.perform(json(post("/api/admin/products/" + id + "/options"), admin, "{\"size\":\"M\",\"stock\":1}"))
                .andExpect(status().isConflict());
        mvc.perform(json(post("/api/admin/products/" + id + "/options"), admin, "{\"size\":\"L\",\"stock\":7}"))
                .andExpect(status().isCreated());
        assertThat(productService.get(id).options()).hasSize(3);
    }

    @Test
    void 판매를_중지하면_보이지_않고_살_수_없다() throws Exception {
        LoginMember buyer = member();
        Long id = product(10);
        cartService.add(buyer.getId(), option(id), 1);
        Long itemId = cartService.list(buyer.getId()).getFirst().id();
        wishService.add(buyer.getId(), id);

        mvc.perform(json(put("/api/admin/products/" + id + "/on-sale"), admin(), "{\"onSale\":false}"))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/products/" + id)).andExpect(status().isNotFound());
        mvc.perform(get("/api/products").param("q", productService.get(id).product().name()))
                .andExpect(jsonPath("$.totalItems").value(0));
        assertThat(wishService.list(buyer.getId())).isEmpty();
        assertThat(cartService.list(buyer.getId()).getFirst().stock()).isZero();
        assertThatThrownBy(() -> order(buyer, itemId, null)).isInstanceOf(ApiException.class);

        productService.changeOnSale(id, true);
        Long orderId = order(buyer, itemId, null);
        assertThat(orderService.get(buyer.getId(), orderId).items().getFirst().onSale()).isTrue();

        // 산 뒤에 판매를 멈추면 주문 내역에서 상품 화면으로 가는 링크를 뺄 수 있게 알려 줍니다.
        productService.changeOnSale(id, false);
        assertThat(orderService.get(buyer.getId(), orderId).items().getFirst().onSale()).isFalse();
        assertThat(orderService.list(buyer.getId()).getFirst().items().getFirst().onSale()).isFalse();
    }

    @Test
    void 재고를_늘리고_줄이되_0보다_작아지지_않는다() throws Exception {
        LoginMember admin = admin();
        Long id = product(5);
        String url = "/api/admin/options/" + option(id) + "/stock";
        mvc.perform(json(post(url), admin, "{\"change\":10}")).andExpect(jsonPath("$.stock").value(15));
        mvc.perform(json(post(url), admin, "{\"change\":-15}")).andExpect(jsonPath("$.stock").value(0));
        mvc.perform(json(post(url), admin, "{\"change\":-1}")).andExpect(status().isConflict());
    }

    @Test
    void 재고_조정과_주문이_겹쳐도_둘_다_반영된다() throws Exception {
        Long id = product(20);
        Long optionId = option(id);
        try (var pool = Executors.newFixedThreadPool(8)) {
            var futures = IntStream.range(0, 16).mapToObj(i -> {
                if (i % 2 == 0) {
                    return pool.submit(() -> productService.adjustStock(optionId, 3));
                }
                LoginMember buyer = member();
                cartService.add(buyer.getId(), optionId, 1);
                Long itemId = cartService.list(buyer.getId()).getFirst().id();
                return pool.submit(() -> order(buyer, itemId, null));
            }).toList();
            for (var future : futures) {
                future.get();
            }
        }
        assertThat(productService.get(id).options().getFirst().stock()).isEqualTo(20 + 8 * 3 - 8);
    }

    @Test
    void 상품을_고치는_동안_팔린_수량을_덮어쓰지_않는다() throws Exception {
        LoginMember buyer = member();
        Long id = product(10);
        cartService.add(buyer.getId(), option(id), 2);
        Long itemId = cartService.list(buyer.getId()).getFirst().id();
        try (var pool = Executors.newSingleThreadExecutor()) {
            transaction.executeWithoutResult(tx -> {
                productRepository.findById(id).orElseThrow();
                try {
                    pool.submit(() -> order(buyer, itemId, null)).get();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
                productService.edit(id, form("고친 이름", 30000));
            });
        }
        var product = productRepository.findById(id).orElseThrow();
        assertThat(product.getName()).isEqualTo("고친 이름");
        assertThat(product.getSalesCount()).isEqualTo(2);
    }

    @Test
    void 가격이_바뀌면_예전_금액으로는_주문되지_않는다() {
        LoginMember buyer = member();
        Long id = product(5);
        cartService.add(buyer.getId(), option(id), 1);
        Long itemId = cartService.list(buyer.getId()).getFirst().id();
        productService.edit(id, form("비싸진 상품", 30000));

        assertThatThrownBy(() -> order(buyer, itemId, 10000L)).isInstanceOf(ApiException.class);
        assertThat(productService.get(id).options().getFirst().stock()).isEqualTo(5);
        order(buyer, itemId, 30000L);
    }

    @Test
    void 쿠폰을_발행하고_발급을_멈춘다() throws Exception {
        LoginMember admin = admin();
        LoginMember early = member();
        String body = """
                {"name":"관리자 쿠폰","discountType":"PERCENT","discountValue":%d,"minOrderPrice":0,\
                "maxDiscountPrice":null,"totalQuantity":5,"expiresAt":"%s"}""";
        String later = Instant.now().plusSeconds(3600).toString();
        mvc.perform(json(post("/api/admin/coupons"), member(), body.formatted(10, later)))
                .andExpect(status().isForbidden());
        mvc.perform(json(post("/api/admin/coupons"), admin, body.formatted(101, later)))
                .andExpect(status().isBadRequest());
        mvc.perform(json(post("/api/admin/coupons"), admin, body.formatted(10, "2020-01-01T00:00:00Z")))
                .andExpect(status().isBadRequest());
        mvc.perform(json(post("/api/admin/coupons"), admin, body.formatted(10, later)))
                .andExpect(status().isCreated());

        Long id = couponRepository.findAll().getLast().getId();
        couponService.issue(early.getId(), id);
        mvc.perform(json(post("/api/admin/coupons/" + id + "/stop"), admin, "{}")).andExpect(status().isNoContent());
        assertThatThrownBy(() -> couponService.issue(member().getId(), id)).isInstanceOf(ApiException.class);
        assertThat(couponService.mine(early.getId())).noneMatch(c -> c.used() || c.expired());
    }

    @Test
    void 배송은_한_단계씩_나아가고_시작하면_취소할_수_없다() throws Exception {
        LoginMember admin = admin();
        LoginMember buyer = member();
        Long productId = product(5);
        Long id = buy(buyer, productId);
        String url = "/api/admin/shipments/" + orderService.get(buyer.getId(), id).shipments().getFirst().id() + "/status";

        mvc.perform(json(put(url), buyer, "{\"status\":\"PREPARING\"}")).andExpect(status().isForbidden());
        mvc.perform(json(put(url), admin, "{\"status\":\"SHIPPING\"}")).andExpect(status().isConflict());
        mvc.perform(json(put(url), admin, "{\"status\":\"CANCELED\"}")).andExpect(status().isConflict());
        for (String next : List.of("PREPARING", "SHIPPING")) {
            mvc.perform(json(put(url), admin, "{\"status\":\"" + next + "\"}")).andExpect(status().isNoContent());
        }
        mvc.perform(json(put(url), admin, "{\"status\":\"SHIPPING\"}")).andExpect(status().isConflict());
        mvc.perform(json(post("/api/orders/" + id + "/cancel"), buyer, "{}")).andExpect(status().isConflict());
        assertThat(productService.get(productId).options().getFirst().stock()).isEqualTo(4);
        mvc.perform(json(put(url), admin, "{\"status\":\"DELIVERED\"}")).andExpect(status().isNoContent());

        // 배송이 진행되어도 구매한 회원은 리뷰를 쓸 수 있습니다.
        assertThat(reviewService.mine(buyer.getId(), productId).purchased()).isTrue();
        mvc.perform(get("/api/admin/orders").param("status", "DELIVERED").with(user(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value(id));
        assertThat(orderService.listAll(OrderStatus.SHIPPING, 0).items()).noneMatch(o -> o.id().equals(id));
        mvc.perform(json(put("/api/admin/shipments/999999/status"), admin, "{\"status\":\"PREPARING\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void 배송을_준비하는_동안은_취소할_수_있다() {
        LoginMember buyer = member();
        Long productId = product(5);
        Long id = buy(buyer, productId);
        shipping.changeStatus(id, OrderStatus.PREPARING);
        orderService.cancel(buyer.getId(), id);
        assertThat(productService.get(productId).options().getFirst().stock()).isEqualTo(5);
        assertThatThrownBy(() -> shipping.changeStatus(id, OrderStatus.SHIPPING))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void 취소와_배송_시작이_겹치면_하나만_된다() throws Exception {
        LoginMember buyer = member();
        Long productId = product(50);
        try (var pool = Executors.newFixedThreadPool(2)) {
            for (int i = 0; i < 10; i++) {
                int before = productService.get(productId).options().getFirst().stock();
                Long id = buy(buyer, productId);
                shipping.changeStatus(id, OrderStatus.PREPARING);
                var start = new CyclicBarrier(2);
                var ship = pool.submit(() -> succeeds(start, () -> shipping.changeStatus(id, OrderStatus.SHIPPING)));
                var cancel = pool.submit(() -> succeeds(start, () -> orderService.cancel(buyer.getId(), id)));

                assertThat(ship.get()).isNotEqualTo(cancel.get());
                boolean canceled = cancel.get();
                assertThat(orderService.get(buyer.getId(), id).status())
                        .isEqualTo(canceled ? OrderStatus.CANCELED : OrderStatus.SHIPPING);
                assertThat(productService.get(productId).options().getFirst().stock())
                        .isEqualTo(canceled ? before : before - 1);
            }
        }
    }

    private static boolean succeeds(CyclicBarrier start, Runnable task) throws Exception {
        start.await();
        try {
            task.run();
            return true;
        } catch (ApiException e) {
            return false;
        }
    }

    private Long buy(LoginMember buyer, Long productId) {
        cartService.add(buyer.getId(), option(productId), 1);
        return order(buyer, cartService.list(buyer.getId()).getFirst().id(), null);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, LoginMember member,
                                                      String body) {
        return request.with(user(member)).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private Long order(LoginMember buyer, Long itemId, Long expectedPrice) {
        return orderService.place(buyer.getId(), Set.of(itemId), "테스터", "010-0000-0000", "서울시 테스트로 1",
                null, 0, expectedPrice);
    }

    private Long product(int stock) {
        return productService.create(form("관리-" + UUID.randomUUID(), 10000), List.of(new NewOption("M", stock)));
    }

    private static ProductForm form(String name, int price) {
        return new ProductForm("소금창고", name, SubCategory.TSHIRT, "설명", price, 0, "#000000");
    }

    private Long option(Long productId) {
        return productService.get(productId).options().getFirst().id();
    }

    private LoginMember member() {
        String email = email();
        memberService.signUp(email, "test-pass-1", "테스터");
        return memberService.loadUserByUsername(email);
    }

    private LoginMember admin() {
        String email = email();
        memberService.createAdmin(email, "test-pass-1");
        return memberService.loadUserByUsername(email);
    }

    private static String email() {
        return UUID.randomUUID() + "@example.com";
    }
}
