package com.gyeol.shop.pricealert;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.gyeol.shop.MailpitConfiguration;
import com.gyeol.shop.TestcontainersConfiguration;
import com.gyeol.shop.cart.CartService;
import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.coupon.Coupon;
import com.gyeol.shop.coupon.CouponRepository;
import com.gyeol.shop.coupon.CouponService;
import com.gyeol.shop.coupon.DiscountType;
import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.member.MemberGrade;
import com.gyeol.shop.member.MemberService;
import com.gyeol.shop.order.OrderService;
import com.gyeol.shop.order.OrderStatus;
import com.gyeol.shop.pricealert.PriceAlertService.AlertResponse;
import com.gyeol.shop.product.AdminProductService;
import com.gyeol.shop.product.AdminProductService.NewOption;
import com.gyeol.shop.product.AdminProductService.ProductForm;
import com.gyeol.shop.product.LimitedRelease;
import com.gyeol.shop.product.SubCategory;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** 예약 실행은 끄고 checker.check()를 직접 부릅니다. */
@Import({TestcontainersConfiguration.class, MailpitConfiguration.class})
@SpringBootTest(properties = {"app.price-alert.check-interval=1d", "app.mail.poll-interval=1d"})
@AutoConfigureMockMvc
class PriceAlertTests {

    private static final String URL = "/api/price-alerts";

    @Autowired MockMvc mvc;
    @Autowired MemberService memberService;
    @Autowired AdminProductService productService;
    @Autowired CartService cartService;
    @Autowired OrderService orderService;
    @Autowired CouponService couponService;
    @Autowired CouponRepository couponRepository;
    @Autowired PriceAlertService alertService;
    @Autowired PriceAlertChecker checker;
    @Autowired JdbcTemplate jdbc;

    /** 샘플 쿠폰이나 다른 테스트가 만든 쿠폰이 가격에 섞이지 않게, 테스트하는 동안만 기간이 끝난 것으로 둡니다. */
    @BeforeEach
    void hideOtherCoupons() {
        jdbc.update("update coupon set expires_at = expires_at - interval 300 year");
        jdbc.update("delete from price_alert");
    }

    @AfterEach
    void showOtherCoupons() {
        jdbc.update("update coupon set expires_at = now() - interval 1 day where expires_at > '1900-01-01'");
        jdbc.update("update coupon set expires_at = expires_at + interval 300 year where expires_at < '1900-01-01'");
    }

    @Test
    void 상품_가격이_내려가면_알리고_읽고_지울_수_있다() throws Exception {
        LoginMember member = member();
        Long productId = product(50_000, 3);
        Long optionId = option(productId);
        String body = "{\"targetPrice\":45000}";
        mvc.perform(put(URL + "/" + optionId).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(put(URL + "/" + optionId).with(user(member)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isNoContent());
        mvc.perform(put(URL + "/" + optionId).with(user(member)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());

        edit(productId, 45_010);
        checker.check();
        assertThat(only(member).reachedAt()).isNull();
        edit(productId, 45_000);
        checker.check();
        mvc.perform(get(URL + "/unread-count").with(user(member))).andExpect(jsonPath("$.count").value(1));
        mvc.perform(get(URL).with(user(member)))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].targetPrice").value(45_000))
                .andExpect(jsonPath("$[0].reachedPrice").value(45_000))
                .andExpect(jsonPath("$[0].price.couponName").isEmpty());

        mvc.perform(post(URL + "/read").with(user(member)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"optionIds\":[" + optionId + "]}")).andExpect(status().isNoContent());
        assertThat(alertService.countUnread(member.getId())).isZero();

        // 한 번 알린 신청은 가격이 오르내려도 다시 알리지 않고, 새로 신청하면 다시 기다립니다.
        edit(productId, 50_000);
        checker.check();
        edit(productId, 40_000);
        checker.check();
        assertThat(only(member)).matches(a -> a.read() && a.reachedPrice() == 45_000 && a.price().price() == 40_000);
        alertService.request(member.getId(), optionId, 30_000);
        assertThat(only(member)).matches(a -> !a.read() && a.reachedAt() == null && a.targetPrice() == 30_000);

        mvc.perform(delete(URL + "/" + optionId).with(user(member)).with(csrf())).andExpect(status().isNoContent());
        assertThat(alertService.list(member.getId())).isEmpty();
    }

    @Test
    void 쿠폰이_나오면_상품_가격이_그대로여도_알리고_그_가격으로_주문된다() {
        LoginMember member = member();
        Long optionId = option(product(49_990, 3));
        alertService.request(member.getId(), optionId, 42_500);
        // 최소 주문 금액이 이 상품 하나로 채워지지 않는 쿠폰은 세지 않습니다.
        coupon(DiscountType.PERCENT, 50, 50_000, 10, null);
        // 정률은 10원 미만을 버려 7,490원을 깎습니다.
        Long couponId = coupon(DiscountType.PERCENT, 15, 0, 10, null);
        checker.check();

        AlertResponse alert = only(member);
        assertThat(alert.reachedPrice()).isEqualTo(42_500);
        assertThat(alert.price().received()).isFalse();
        Long memberCouponId = couponService.issue(member.getId(), couponId);
        assertThat(only(member).price()).matches(p -> p.received() && p.price() == 42_500);
        Long orderId = buy(member, optionId, memberCouponId);
        assertThat(orderService.get(member.getId(), orderId).totalPrice()).isEqualTo(alert.reachedPrice());
    }

    @Test
    void 회원마다_받은_쿠폰과_쓴_쿠폰에_따라_다르게_알린다() {
        LoginMember owner = member();
        LoginMember late = member();
        LoginMember used = member();
        Long couponId = coupon(DiscountType.FIXED, 10_000, 0, 2, null);
        couponService.issue(owner.getId(), couponId);
        Long usedCouponId = couponService.issue(used.getId(), couponId);
        Long orderId = buy(used, option(product(20_000, 1)), usedCouponId);

        Long productId = product(60_000, 3);
        Long optionId = option(productId);
        for (LoginMember member : List.of(owner, late, used)) {
            alertService.request(member.getId(), optionId, 45_000);
        }
        edit(productId, 55_000);
        checker.check();
        // 쿠폰이 다 나가서 이미 받아 둔 회원만 45,000원에 살 수 있습니다.
        assertThat(only(owner).reachedPrice()).isEqualTo(45_000);
        assertThat(only(late).reachedAt()).isNull();
        assertThat(only(used).reachedAt()).isNull();

        // 주문을 취소해 쿠폰이 돌아오면 그 회원의 구매가도 내려갑니다.
        orderService.cancel(used.getId(), orderId);
        checker.check();
        assertThat(only(used).reachedPrice()).isEqualTo(45_000);
        assertThat(only(late).reachedAt()).isNull();
    }

    @Test
    void 등급_쿠폰은_등급이_되는_회원에게만_센다() {
        LoginMember bronze = member();
        LoginMember silver = member();
        Long optionId = option(product(50_000, 3));
        alertService.request(bronze.getId(), optionId, 40_000);
        alertService.request(silver.getId(), optionId, 40_000);
        coupon(DiscountType.FIXED, 10_000, 0, 10, MemberGrade.SILVER);
        checker.check();
        assertThat(only(silver).reachedAt()).isNull();

        Long orderId = buy(silver, option(product(200_000, 1)), null);
        for (var next : List.of(OrderStatus.PREPARING, OrderStatus.SHIPPING, OrderStatus.DELIVERED)) {
            orderService.changeStatus(orderId, next);
        }
        checker.check();
        assertThat(only(silver).reachedPrice()).isEqualTo(40_000);
        assertThat(only(bronze).reachedAt()).isNull();
    }

    @Test
    void 기간이_끝난_쿠폰은_세지_않는다() {
        LoginMember member = member();
        Long optionId = option(product(50_000, 3));
        alertService.request(member.getId(), optionId, 40_000);
        Long couponId = coupon(DiscountType.FIXED, 10_000, 0, 10, null);
        couponService.issue(member.getId(), couponId);
        jdbc.update("update coupon set expires_at = now() - interval 2 day where id = ?", couponId);
        checker.check();
        assertThat(only(member).reachedAt()).isNull();
    }

    @Test
    void 품절이거나_발매_전이거나_판매를_멈춘_상품은_살_수_있게_된_뒤에_알린다() {
        LoginMember member = member();
        Long productId = product(50_000, 0);
        Long optionId = option(productId);
        alertService.request(member.getId(), optionId, 40_000);
        edit(productId, 40_000);
        checker.check();
        assertThat(only(member).reachedAt()).isNull();

        productService.changeOnSale(productId, false);
        productService.adjustStock(optionId, 1);
        checker.check();
        productService.changeRelease(productId, new LimitedRelease(Instant.now().plus(Duration.ofHours(1)), 1));
        productService.changeOnSale(productId, true);
        checker.check();
        assertThat(only(member).reachedAt()).isNull();

        productService.changeRelease(productId, null);
        checker.check();
        assertThat(only(member).reachedPrice()).isEqualTo(40_000);
    }

    @Test
    void 타임세일이_시작돼_희망_가격이_되면_끝나는_시각과_함께_알린다() {
        LoginMember member = member();
        Long productId = product(50_000, 3);
        Long optionId = option(productId);
        coupon(DiscountType.PERCENT, 10, 0, 10, null);
        alertService.request(member.getId(), optionId, 36_000);
        Instant now = Instant.now();

        productService.changeTimeSale(productId, 20, now.plus(Duration.ofHours(1)), now.plus(Duration.ofHours(2)));
        checker.check();
        assertThat(only(member).reachedAt()).as("시작하기 전").isNull();

        Instant endsAt = Instant.parse("2099-01-01T03:30:00Z");
        productService.changeTimeSale(productId, 20, now, endsAt);
        checker.check();
        // 40,000원에서 쿠폰 10%를 뺀 값입니다.
        assertThat(only(member).reachedPrice()).isEqualTo(36_000);
        assertThat(mails(member)).singleElement().asString().contains("36,000원", "2099년 1월 1일 오후 12:30까지만", "쿠폰");
        assertThatThrownBy(() -> alertService.request(member.getId(), optionId, 36_000))
                .as("세일 중에는 세일 가격보다 낮게만 건다").isInstanceOf(ApiException.class).hasMessageContaining("36,000원보다");
    }

    @Test
    void 이미_끝난_타임세일_가격으로는_알리지_않는다() {
        LoginMember member = member();
        Long productId = product(50_000, 3);
        alertService.request(member.getId(), option(productId), 40_000);
        Instant now = Instant.now();
        productService.changeTimeSale(productId, 20, now.minusSeconds(10), now.plusSeconds(3600));
        jdbc.update("update product set time_sale_ends_at = utc_timestamp(6) where id = ?", productId);
        checker.check();
        assertThat(only(member).reachedAt()).isNull();
    }

    @Test
    void 지금_구매가보다_낮은_가격만_신청할_수_있다() throws Exception {
        LoginMember member = member();
        Long productId = product(50_000, 3);
        Long optionId = option(productId);
        coupon(DiscountType.FIXED, 5_000, 0, 10, null);
        mvc.perform(get(URL + "/products/" + productId + "/price").with(user(member)))
                .andExpect(jsonPath("$.price").value(45_000))
                .andExpect(jsonPath("$.received").value(false));
        assertThatThrownBy(() -> alertService.request(member.getId(), optionId, 45_000))
                .isInstanceOf(ApiException.class).hasMessageContaining("45,000원보다");
        alertService.request(member.getId(), optionId, 44_990);

        productService.changeOnSale(productId, false);
        mvc.perform(put(URL + "/" + optionId).with(user(member)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetPrice\":1000}")).andExpect(status().isNotFound());
        assertThat(alertService.list(member.getId())).isEmpty();
    }

    @Test
    void 서버_여러_대가_함께_확인해도_회원과_상품마다_메일을_한_통만_만든다() throws Exception {
        LoginMember first = member();
        LoginMember second = member();
        Long productId = productService.create(form(50_000), List.of(new NewOption("M", 1), new NewOption("L", 1)));
        for (var option : productService.get(productId).options()) {
            alertService.request(first.getId(), option.id(), 45_000);
        }
        alertService.request(second.getId(), option(productId), 45_000);
        coupon(DiscountType.FIXED, 5_000, 0, 10, null);

        try (var pool = Executors.newFixedThreadPool(4)) {
            Callable<Object> server = Executors.callable(checker::check);
            for (var done : pool.invokeAll(List.of(server, server, server, server))) {
                done.get();
            }
        }
        assertThat(mails(first)).singleElement().asString().contains("45,000원", "M, L", "먼저 받아 주세요", "/coupons");
        assertThat(mails(second)).hasSize(1);
    }

    @Test
    void 이메일을_인증하지_않은_회원에게는_사이트_안에서만_알린다() {
        LoginMember member = member();
        jdbc.update("update member set email_verified_at = null where id = ?", member.getId());
        Long productId = product(50_000, 3);
        alertService.request(member.getId(), option(productId), 40_000);
        edit(productId, 40_000);
        checker.check();
        assertThat(only(member).reachedAt()).isNotNull();
        assertThat(mails(member)).isEmpty();
    }

    private List<String> mails(LoginMember member) {
        return jdbc.queryForList("select body from mail_message where recipient = ?", String.class, member.getUsername());
    }

    private AlertResponse only(LoginMember member) {
        var alerts = alertService.list(member.getId());
        assertThat(alerts).hasSize(1);
        return alerts.getFirst();
    }

    private Long buy(LoginMember buyer, Long optionId, Long memberCouponId) {
        cartService.add(buyer.getId(), optionId, 1);
        return orderService.place(buyer.getId(), Set.of(cartService.list(buyer.getId()).getFirst().id()),
                "테스터", "010-0000-0000", "서울시 테스트로 1", memberCouponId, 0, null);
    }

    private Long coupon(DiscountType type, int value, int minOrderPrice, int quantity, MemberGrade minGrade) {
        return couponRepository.save(Coupon.builder().name("쿠폰").discountType(type).discountValue(value)
                .minOrderPrice(minOrderPrice).totalQuantity(quantity).minGrade(minGrade)
                .expiresAt(Instant.now().plus(Duration.ofDays(1))).build()).getId();
    }

    private Long product(int price, int stock) {
        return productService.create(form(price), List.of(new NewOption("M", stock)));
    }

    private void edit(Long productId, int price) {
        productService.edit(productId, form(price));
    }

    private static ProductForm form(int price) {
        return new ProductForm("소금창고", "희망 가격 상품", SubCategory.TSHIRT, "설명", price, 0, "#000000");
    }

    private Long option(Long productId) {
        return productService.get(productId).options().getFirst().id();
    }

    private LoginMember member() {
        String email = UUID.randomUUID() + "@example.com";
        memberService.signUp(email, "test-pass-1", "테스터");
        jdbc.update("update member set email_verified_at = utc_timestamp(6) where email = ?", email);
        return memberService.loadUserByUsername(email);
    }
}
