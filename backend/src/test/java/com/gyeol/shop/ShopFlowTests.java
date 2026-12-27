package com.gyeol.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.gyeol.shop.cart.CartService;
import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.member.MemberService;
import com.gyeol.shop.order.OrderService;
import com.gyeol.shop.product.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ShopFlowTests {

    @Autowired MockMvc mvc;
    @Autowired MemberService memberService;
    @Autowired CartService cartService;
    @Autowired OrderService orderService;
    @Autowired AdminProductService productService;
    @Autowired BrandRepository brandRepository;
    @Autowired ProductRepository productRepository;
    @Autowired ProductOptionRepository optionRepository;

    @Test
    void 가입하고_로그인하면_세션이_유지된다() throws Exception {
        String email = email();
        String signup = """
                {"email":"%s","password":"test-pass-1","name":"테스터"}""".formatted(email);
        mvc.perform(post("/api/auth/signup").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(signup))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/auth/signup").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(signup))
                .andExpect(status().isConflict());

        var session = mvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"email":"%s","password":"test-pass-1"}""".formatted(email)))
                .andExpect(status().isOk()).andReturn().getResponse().getCookie("SESSION");
        mvc.perform(get("/api/auth/me").cookie(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(email));
        mvc.perform(post("/api/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"%s","password":"wrong-pass"}""".formatted(email)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void 로그인과_CSRF_토큰이_없으면_막는다() throws Exception {
        mvc.perform(get("/api/cart")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/cart").with(user(member())).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"optionId\":1,\"quantity\":1}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void 상품을_분류와_검색어로_찾는다() throws Exception {
        mvc.perform(get("/api/products").param("category", "BAG").param("sort", "PRICE_ASC").param("q", "토트"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].salePrice").value(40500));
        mvc.perform(get("/api/products").param("q", "%"))
                .andExpect(jsonPath("$.totalItems").value(0));
        mvc.perform(get("/api/products").param("category", "NOPE")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/products/999999")).andExpect(status().isNotFound());
    }

    @Test
    void 주문하면_재고가_줄고_장바구니가_비며_남의_주문은_볼_수_없다() throws Exception {
        LoginMember buyer = member();
        Long optionId = option(5);
        cartService.add(buyer.getId(), optionId, 1);
        cartService.add(buyer.getId(), optionId, 1);
        var line = cartService.list(buyer.getId()).getFirst();
        assertThat(line.quantity()).isEqualTo(2);

        Long orderId = order(buyer, line.id());

        assertThat(stock(optionId)).isEqualTo(3);
        assertThat(cartService.list(buyer.getId())).isEmpty();
        assertThat(orderService.get(buyer.getId(), orderId).totalPrice()).isEqualTo(18000);
        mvc.perform(get("/api/orders/" + orderId).with(user(member()))).andExpect(status().isNotFound());
    }

    @Test
    void 재고가_부족하면_주문_전체가_취소된다() {
        LoginMember first = member();
        LoginMember second = member();
        Long scarce = option(1);
        Long plenty = option(5);
        cartService.add(first.getId(), scarce, 1);
        cartService.add(second.getId(), scarce, 1);
        cartService.add(second.getId(), plenty, 1);
        order(first, cartService.list(first.getId()).getFirst().id());

        Long[] ids = cartService.list(second.getId()).stream().map(CartService.CartLine::id).toArray(Long[]::new);
        assertThatThrownBy(() -> order(second, ids)).isInstanceOf(ApiException.class);
        assertThat(stock(plenty)).isEqualTo(5);
        assertThat(cartService.list(second.getId())).hasSize(2);
    }

    @Test
    void 동시에_주문해도_재고보다_많이_팔리지_않는다() throws Exception {
        Long optionId = option(3);
        List<Callable<Long>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            LoginMember buyer = member();
            cartService.add(buyer.getId(), optionId, 1);
            Long itemId = cartService.list(buyer.getId()).getFirst().id();
            tasks.add(() -> order(buyer, itemId));
        }
        assertThat(successes(tasks)).isEqualTo(3);
        assertThat(stock(optionId)).isZero();
    }

    @Test
    void 주문_버튼을_두_번_눌러도_한_번만_주문된다() throws Exception {
        LoginMember buyer = member();
        Long optionId = option(5);
        cartService.add(buyer.getId(), optionId, 1);
        Long itemId = cartService.list(buyer.getId()).getFirst().id();
        assertThat(successes(List.of(() -> order(buyer, itemId), () -> order(buyer, itemId)))).isEqualTo(1);
        assertThat(stock(optionId)).isEqualTo(4);
        assertThat(orderService.list(buyer.getId())).hasSize(1);
    }

    @Test
    void 재고보다_많이_담겨도_수량을_하나씩_줄일_수_있다() {
        LoginMember buyer = member();
        Long optionId = option(10);
        cartService.add(buyer.getId(), optionId, 10);
        Long itemId = cartService.list(buyer.getId()).getFirst().id();
        productService.adjustStock(optionId, -7);

        cartService.changeQuantity(buyer.getId(), itemId, 9);
        assertThat(cartService.list(buyer.getId()).getFirst().quantity()).isEqualTo(9);
        assertThatThrownBy(() -> cartService.changeQuantity(buyer.getId(), itemId, 10)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> order(buyer, itemId)).isInstanceOf(ApiException.class);
    }

    @Test
    void 나눠_담아도_한_사이즈는_99개까지만_담는다() {
        LoginMember buyer = member();
        Long optionId = option(200);
        cartService.add(buyer.getId(), optionId, 98);
        cartService.add(buyer.getId(), optionId, 1);
        assertThatThrownBy(() -> cartService.add(buyer.getId(), optionId, 1)).isInstanceOf(ApiException.class);
        assertThat(cartService.list(buyer.getId()).getFirst().quantity()).isEqualTo(99);
    }

    @Test
    void 판매를_멈춘_상품은_장바구니에_표시하고_이미_없는_줄은_지워도_된다() throws Exception {
        LoginMember buyer = member();
        Long optionId = option(5);
        cartService.add(buyer.getId(), optionId, 1);
        var line = cartService.list(buyer.getId()).getFirst();
        assertThat(line.onSale()).isTrue();
        productService.changeOnSale(line.productId(), false);
        mvc.perform(get("/api/cart").with(user(buyer)))
                .andExpect(jsonPath("$[0].onSale").value(false)).andExpect(jsonPath("$[0].stock").value(0));

        mvc.perform(get("/api/cart/count").with(user(buyer))).andExpect(jsonPath("$.count").value(1));

        var remove = delete("/api/cart/" + line.id()).with(csrf());
        mvc.perform(remove.with(user(member()))).andExpect(status().isNoContent());
        assertThat(cartService.list(buyer.getId())).hasSize(1);
        for (int i = 0; i < 2; i++) {
            mvc.perform(delete("/api/cart/" + line.id()).with(csrf()).with(user(buyer))).andExpect(status().isNoContent());
        }
        assertThat(cartService.list(buyer.getId())).isEmpty();
    }

    @Test
    void 같은_회원의_장바구니_요청과_주문이_겹쳐도_오류가_나지_않는다() throws Exception {
        LoginMember buyer = member();
        Long optionId = option(100000);
        for (int round = 0; round < 40; round++) {
            cartService.add(buyer.getId(), optionId, 2);
            Long itemId = cartService.list(buyer.getId()).getFirst().id();
            successes(List.of(
                    () -> order(buyer, itemId),
                    () -> {
                        cartService.add(buyer.getId(), optionId, 1);
                        return null;
                    },
                    () -> {
                        cartService.changeQuantity(buyer.getId(), itemId, 1);
                        return null;
                    },
                    () -> {
                        cartService.remove(buyer.getId(), itemId);
                        return null;
                    }));
        }
        assertThat(cartService.list(buyer.getId())).hasSizeLessThanOrEqualTo(1);
    }

    @Test
    void 쓸_수_없는_비밀번호는_가입할_때_막는다() throws Exception {
        signUp("가".repeat(24)).andExpect(status().isCreated());
        signUp("가".repeat(25)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("너무 깁니다")));
        signUp("a".repeat(64)).andExpect(status().isCreated());
        signUp(" ".repeat(8)).andExpect(status().isBadRequest());
    }

    private ResultActions signUp(String password) throws Exception {
        return mvc.perform(post("/api/auth/signup").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s","password":"%s","name":"테스터"}""".formatted(email(), password)));
    }

    /** 동시에 실행하고 성공한 수를 셉니다. ApiException이 아닌 오류는 테스트 실패로 처리합니다. */
    private static int successes(List<Callable<Long>> tasks) throws Exception {
        var start = new CountDownLatch(1);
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
            start.countDown();
            int sum = 0;
            for (var future : futures) {
                sum += future.get();
            }
            return sum;
        }
    }

    private Long order(LoginMember buyer, Long... itemIds) {
        return orderService.place(buyer.getId(), Set.of(itemIds), "테스터", "010-0000-0000", "서울시 테스트로 1", null, 0, null);
    }

    private LoginMember member() {
        String email = email();
        memberService.signUp(email, "test-pass-1", "테스터");
        return memberService.loadUserByUsername(email);
    }

    private static String email() {
        return UUID.randomUUID() + "@example.com";
    }

    private Long option(int stock) {
        Brand brand = brandRepository.save(new Brand("테스트-" + UUID.randomUUID().toString().substring(0, 8)));
        Product product = Product.builder().brand(brand).name("테스트 상품").subCategory(SubCategory.TSHIRT)
                .description("테스트").listPrice(10000).discountRate(10).colorHex("#000000")
                .createdAt(Instant.now()).build();
        product.addOption("M", stock);
        return productRepository.save(product).getOptions().getFirst().getId();
    }

    private int stock(Long optionId) {
        return optionRepository.findById(optionId).orElseThrow().getStock();
    }
}
