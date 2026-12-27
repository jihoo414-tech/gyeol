package com.gyeol.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.gyeol.shop.cart.CartService;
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
import com.gyeol.shop.product.ProductRepository;
import com.gyeol.shop.product.SubCategory;
import com.gyeol.shop.restock.RestockAlertService;
import com.gyeol.shop.restock.RestockAlertService.AlertResponse;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class RestockAlertTests {

    private static final String URL = "/api/restock-alerts";

    @Autowired MockMvc mvc;
    @Autowired MemberService memberService;
    @Autowired AdminProductService productService;
    @Autowired CartService cartService;
    @Autowired OrderService orderService;
    @Autowired TestShipping shipping;
    @Autowired ReturnService returnService;
    @Autowired RestockAlertService alertService;
    @Autowired ProductRepository productRepository;
    @Autowired TransactionTemplate transaction;

    @Test
    void 품절된_사이즈에_신청하고_재고가_들어오면_읽지_않은_알림이_된다() throws Exception {
        LoginMember member = member();
        LoginMember other = member();
        Long optionId = option(product(0));
        mvc.perform(put(URL + "/" + optionId).with(csrf())).andExpect(status().isUnauthorized());
        // 두 번 신청해도 하나만 남습니다.
        for (int i = 0; i < 2; i++) {
            mvc.perform(put(URL + "/" + optionId).with(user(member)).with(csrf())).andExpect(status().isNoContent());
        }
        alertService.request(other.getId(), optionId);
        mvc.perform(get(URL).with(user(member)))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].optionId").value(optionId))
                .andExpect(jsonPath("$[0].size").value("M"))
                .andExpect(jsonPath("$[0].restockedAt").isEmpty());
        assertThat(alertService.countUnread(member.getId())).isZero();

        productService.adjustStock(optionId, 3);
        mvc.perform(get(URL + "/unread-count").with(user(member))).andExpect(jsonPath("$.count").value(1));
        assertThat(only(member).stock()).isEqualTo(3);

        mvc.perform(post(URL + "/read").with(user(member)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"optionIds\":[" + optionId + "]}")).andExpect(status().isNoContent());
        assertThat(alertService.countUnread(member.getId())).isZero();
        assertThat(only(member).read()).isTrue();
        assertThat(alertService.countUnread(other.getId())).isEqualTo(1);

        mvc.perform(delete(URL + "/" + optionId).with(user(member)).with(csrf())).andExpect(status().isNoContent());
        assertThat(alertService.list(member.getId())).isEmpty();
        assertThat(alertService.list(other.getId())).hasSize(1);
    }

    @Test
    void 살_수_있거나_팔지_않는_상품에는_신청할_수_없다() throws Exception {
        LoginMember member = member();
        mvc.perform(put(URL + "/" + option(product(1))).with(user(member)).with(csrf()))
                .andExpect(status().isConflict());
        Long stopped = product(0);
        productService.changeOnSale(stopped, false);
        mvc.perform(put(URL + "/" + option(stopped)).with(user(member)).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(put(URL + "/999999").with(user(member)).with(csrf())).andExpect(status().isNotFound());
    }

    @Test
    void 다시_품절되면_새로_신청할_수_있다() {
        LoginMember member = member();
        Long optionId = option(product(0));
        alertService.request(member.getId(), optionId);
        productService.adjustStock(optionId, 1);
        alertService.markRead(member.getId(), Set.of(optionId));
        productService.adjustStock(optionId, -1);
        assertThat(only(member).restockedAt()).isNotNull();
        assertThat(only(member).stock()).isZero();

        alertService.request(member.getId(), optionId);
        assertThat(only(member).restockedAt()).isNull();
        productService.adjustStock(optionId, 1);
        assertThat(alertService.countUnread(member.getId())).isEqualTo(1);
    }

    @Test
    void 주문_취소로_돌아온_재고도_알린다() {
        LoginMember buyer = member();
        LoginMember waiting = member();
        Long optionId = option(product(1));
        Long orderId = buy(buyer, optionId);
        alertService.request(waiting.getId(), optionId);

        orderService.cancel(buyer.getId(), orderId);
        assertThat(alertService.countUnread(waiting.getId())).isEqualTo(1);
    }

    @Test
    void 반품을_완료해_재고가_돌아올_때만_알린다() {
        LoginMember waiting = member();
        for (var reason : List.of(ReturnReason.SIZE, ReturnReason.DEFECT)) {
            LoginMember buyer = member();
            Long optionId = option(product(1));
            Long orderId = buy(buyer, optionId);
            alertService.request(waiting.getId(), optionId);
            for (var next : List.of(OrderStatus.PREPARING, OrderStatus.SHIPPING, OrderStatus.DELIVERED)) {
                shipping.changeStatus(orderId, next);
            }
            Long itemId = orderService.get(buyer.getId(), orderId).items().getFirst().id();
            Long returnId = returnService.request(buyer.getId(), orderId, itemId, 1, reason, null, null);
            assertThat(alert(waiting, optionId).restockedAt()).isNull();

            returnService.complete(returnId);
            // 불량품은 다시 팔지 않으므로 재고가 늘지 않습니다.
            assertThat(alert(waiting, optionId).restockedAt() != null).isEqualTo(reason == ReturnReason.SIZE);
        }
    }

    @Test
    void 판매를_멈춘_동안_들어온_재고는_다시_판매할_때_알린다() {
        LoginMember member = member();
        Long productId = product(0);
        Long optionId = option(productId);
        alertService.request(member.getId(), optionId);
        productService.changeOnSale(productId, false);
        productService.adjustStock(optionId, 2);
        assertThat(alertService.countUnread(member.getId())).isZero();
        assertThat(alertService.list(member.getId())).isEmpty();

        productService.changeOnSale(productId, true);
        assertThat(alertService.countUnread(member.getId())).isEqualTo(1);
    }

    @Test
    void 신청과_입고가_겹쳐도_알림이_빠지지_않는다() throws Exception {
        LoginMember member = member();
        try (var pool = Executors.newFixedThreadPool(2)) {
            for (int i = 0; i < 20; i++) {
                Long optionId = option(product(0));
                var start = new CyclicBarrier(2);
                var request = pool.submit(() -> {
                    start.await();
                    try {
                        alertService.request(member.getId(), optionId);
                        return true;
                    } catch (ApiException e) {
                        return false;
                    }
                });
                var restock = pool.submit(() -> {
                    start.await();
                    return productService.adjustStock(optionId, 1);
                });
                restock.get();
                // 신청이 받아들여졌다면 반드시 재입고로 바뀌어 있어야 합니다.
                if (request.get()) {
                    assertThat(alert(member, optionId).restockedAt()).isNotNull();
                } else {
                    assertThat(alertService.list(member.getId())).noneMatch(a -> a.optionId().equals(optionId));
                }
            }
        }
    }

    /** 취소와 반품은 알림 행 다음에 상품 행을 잠급니다. 재고 조정이 상품 행까지 기다리면 서로 막힐 수 있습니다. */
    @Test
    void 상품_행이_잠겨_있어도_재고를_조정하고_알린다() {
        LoginMember member = member();
        Long productId = product(0);
        Long optionId = option(productId);
        alertService.request(member.getId(), optionId);

        try (var pool = Executors.newSingleThreadExecutor()) {
            transaction.executeWithoutResult(tx -> {
                productRepository.changeSalesCount(productId, 1);
                assertThat(pool.submit(() -> productService.adjustStock(optionId, 1)))
                        .succeedsWithin(Duration.ofSeconds(5));
            });
        }
        assertThat(alertService.countUnread(member.getId())).isEqualTo(1);
    }

    @Test
    void 판매_재개와_입고가_겹쳐도_알림이_빠지지_않는다() throws Exception {
        LoginMember member = member();
        try (var pool = Executors.newFixedThreadPool(2)) {
            for (int i = 0; i < 20; i++) {
                Long productId = product(0);
                Long optionId = option(productId);
                alertService.request(member.getId(), optionId);
                productService.changeOnSale(productId, false);
                var start = new CyclicBarrier(2);
                var resume = pool.submit(() -> {
                    start.await();
                    productService.changeOnSale(productId, true);
                    return null;
                });
                var restock = pool.submit(() -> {
                    start.await();
                    return productService.adjustStock(optionId, 1);
                });
                resume.get();
                restock.get();
                assertThat(alert(member, optionId).restockedAt()).isNotNull();
            }
        }
    }

    private AlertResponse only(LoginMember member) {
        var alerts = alertService.list(member.getId());
        assertThat(alerts).hasSize(1);
        return alerts.getFirst();
    }

    private AlertResponse alert(LoginMember member, Long optionId) {
        return alertService.list(member.getId()).stream().filter(a -> a.optionId().equals(optionId))
                .findFirst().orElseThrow();
    }

    private Long buy(LoginMember buyer, Long optionId) {
        cartService.add(buyer.getId(), optionId, 1);
        return orderService.place(buyer.getId(), Set.of(cartService.list(buyer.getId()).getFirst().id()),
                "테스터", "010-0000-0000", "서울시 테스트로 1", null, 0, null);
    }

    private Long product(int stock) {
        return productService.create(new ProductForm("소금창고", "재입고-" + UUID.randomUUID(), SubCategory.TSHIRT, "설명",
                10000, 0, "#000000"), List.of(new NewOption("M", stock)));
    }

    private Long option(Long productId) {
        return productService.get(productId).options().getFirst().id();
    }

    private LoginMember member() {
        String email = UUID.randomUUID() + "@example.com";
        memberService.signUp(email, "test-pass-1", "테스터");
        return memberService.loadUserByUsername(email);
    }
}
