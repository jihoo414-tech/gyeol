package com.gyeol.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.gyeol.shop.cart.CartService;
import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.coupon.*;
import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.member.MemberService;
import com.gyeol.shop.order.OrderService;
import com.gyeol.shop.order.OrderStatus;
import com.gyeol.shop.product.*;
import com.gyeol.shop.ranking.RankingController;
import com.gyeol.shop.ranking.RankingPeriod;
import com.gyeol.shop.review.ReviewService;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class CouponRankingTests {

    @Autowired MockMvc mvc;
    @Autowired MemberService memberService;
    @Autowired CartService cartService;
    @Autowired OrderService orderService;
    @Autowired CouponService couponService;
    @Autowired ReviewService reviewService;
    @Autowired RankingController rankingController;
    @Autowired CouponRepository couponRepository;
    @Autowired BrandRepository brandRepository;
    @Autowired ProductRepository productRepository;
    @Autowired ProductOptionRepository optionRepository;
    @Autowired JdbcTemplate jdbc;

    @Test
    void 쿠폰은_로그인한_회원이_한_번만_받는다() throws Exception {
        LoginMember member = member();
        Long couponId = coupon(DiscountType.FIXED, 1000, 0, null, 10);
        mvc.perform(get("/api/coupons")).andExpect(status().isOk());
        mvc.perform(get("/api/coupons/mine")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/coupons/" + couponId + "/issue").with(csrf())).andExpect(status().isUnauthorized());

        mvc.perform(post("/api/coupons/" + couponId + "/issue").with(user(member)).with(csrf()))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/coupons/" + couponId + "/issue").with(user(member)).with(csrf()))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/coupons/999999/issue").with(user(member)).with(csrf()))
                .andExpect(status().isNotFound());

        assertThat(couponService.mine(member.getId())).hasSize(1);
        assertThat(couponService.available(member.getId()))
                .filteredOn(c -> c.coupon().id().equals(couponId)).singleElement()
                .matches(CouponService.AvailableCoupon::received);
        assertThat(couponService.available(null)).noneMatch(CouponService.AvailableCoupon::received);
    }

    @Test
    void 동시에_받아도_준비한_수량만_나간다() throws Exception {
        Long couponId = coupon(DiscountType.FIXED, 1000, 0, null, 3);
        List<Callable<?>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            LoginMember member = member();
            tasks.add(() -> couponService.issue(member.getId(), couponId));
        }
        assertThat(successes(tasks)).isEqualTo(3);
        assertThat(couponRepository.findById(couponId).orElseThrow().getIssuedQuantity()).isEqualTo(3);
    }

    @Test
    void 한_회원이_동시에_눌러도_한_장만_받는다() throws Exception {
        LoginMember member = member();
        Long couponId = coupon(DiscountType.FIXED, 1000, 0, null, 10);
        Callable<?> issue = () -> couponService.issue(member.getId(), couponId);
        assertThat(successes(List.of(issue, issue, issue))).isEqualTo(1);
        assertThat(couponRepository.findById(couponId).orElseThrow().getIssuedQuantity()).isEqualTo(1);
    }

    @Test
    void 정액과_정률_쿠폰으로_할인받고_상한을_지킨다() {
        LoginMember member = member();
        // 판매가 9,990원짜리 상품으로 계산합니다.
        assertThat(discount(member, coupon(DiscountType.FIXED, 3000, 0, null, 1))).isEqualTo(3000);
        assertThat(discount(member, coupon(DiscountType.FIXED, 50000, 0, null, 1))).isEqualTo(9990);
        assertThat(discount(member, coupon(DiscountType.PERCENT, 15, 0, null, 1))).isEqualTo(1490);
        assertThat(discount(member, coupon(DiscountType.PERCENT, 50, 0, 2000, 1))).isEqualTo(2000);
        assertThat(couponService.mine(member.getId())).allMatch(CouponService.MyCoupon::used);
    }

    @Test
    void 쓸_수_없는_쿠폰이면_주문_전체가_취소된다() {
        LoginMember member = member();
        LoginMember other = member();
        Product product = product();
        Long tooSmall = couponService.issue(member.getId(), coupon(DiscountType.FIXED, 1000, 10000, null, 1));
        Long someoneElses = couponService.issue(other.getId(), coupon(DiscountType.FIXED, 1000, 0, null, 1));
        Long expiredCoupon = coupon(DiscountType.FIXED, 1000, 0, null, 2);
        Long expired = couponService.issue(member.getId(), expiredCoupon);
        jdbc.update("update coupon set expires_at = date_sub(now(), interval 2 day) where id = ?", expiredCoupon);
        Long itemId = addToCart(member, product);

        for (Long id : List.of(tooSmall, someoneElses, expired)) {
            assertThatThrownBy(() -> order(member, itemId, id)).isInstanceOf(ApiException.class);
        }
        assertThatThrownBy(() -> couponService.issue(other.getId(), expiredCoupon)).isInstanceOf(ApiException.class);

        assertThat(stock(product)).isEqualTo(50);
        assertThat(cartService.list(member.getId())).hasSize(1);
        assertThat(couponService.mine(member.getId())).noneMatch(CouponService.MyCoupon::used);
    }

    @Test
    void 쿠폰_한_장을_두_주문에_동시에_쓸_수_없다() throws Exception {
        LoginMember member = member();
        Long coupon = couponService.issue(member.getId(), coupon(DiscountType.FIXED, 1000, 0, null, 1));
        Long first = addToCart(member, product());
        Long second = addToCart(member, product());
        assertThat(successes(List.of(() -> order(member, first, coupon), () -> order(member, second, coupon))))
                .isEqualTo(1);
        assertThat(orderService.list(member.getId())).hasSize(1);
        assertThat(cartService.list(member.getId())).hasSize(1);
    }

    @Test
    void 랭킹은_기간_안에_팔린_수량으로_정한다() throws Exception {
        LoginMember member = member();
        Product old = product();
        Product recent = product();
        cartService.add(member.getId(), old.getOptions().getFirst().getId(), 40);
        Long oldOrder = order(member, cartService.list(member.getId()).getFirst().id(), null);
        jdbc.update("update orders set ordered_at = date_sub(ordered_at, interval 3 day) where id = ?", oldOrder);
        cartService.add(member.getId(), recent.getOptions().getFirst().getId(), 20);
        order(member, cartService.list(member.getId()).getFirst().id(), null);

        assertThat(top(RankingPeriod.DAILY, Category.TOP)).isEqualTo(recent.getId());
        assertThat(top(RankingPeriod.WEEKLY, Category.TOP)).isEqualTo(old.getId());
        assertThat(rankingController.ranking(RankingPeriod.WEEKLY, null).getFirst().sold()).isEqualTo(40);

        mvc.perform(get("/api/rankings").param("category", "BAG"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].product.name").value("데일리 캔버스 토트"))
                .andExpect(jsonPath("$[0].sold").value(0));
        mvc.perform(get("/api/rankings").param("period", "NOPE")).andExpect(status().isBadRequest());
    }

    @Test
    void 팔린_상품_뒤를_누적_판매량_순서로_겹치지_않게_채운다() {
        // 같은 DB를 쓰는 다른 테스트의 주문이 20칸을 다 채우지 않게 기간 밖으로 옮깁니다.
        jdbc.update("update orders set ordered_at = date_sub(ordered_at, interval 2 day)");
        LoginMember member = member();
        Product sold = product();
        order(member, addToCart(member, sold), null);

        var ranking = rankingController.ranking(RankingPeriod.DAILY, null);
        assertThat(ranking).hasSize(20);
        assertThat(ranking).extracting(r -> r.product().id()).doesNotHaveDuplicates();
        assertThat(ranking).extracting(RankingController.RankingItem::sold)
                .isSortedAccordingTo(Comparator.reverseOrder()).contains(0L);
        assertThat(ranking.stream().filter(r -> r.sold() == 0)
                .map(r -> productRepository.findById(r.product().id()).orElseThrow().getSalesCount()))
                .isSortedAccordingTo(Comparator.reverseOrder());
        assertThat(ranking).anyMatch(r -> r.product().id().equals(sold.getId()) && r.sold() == 1);
    }

    @Test
    void 주문을_취소하면_재고와_쿠폰과_판매량이_돌아온다() throws Exception {
        LoginMember member = member();
        Product product = product();
        Long coupon = couponService.issue(member.getId(), coupon(DiscountType.FIXED, 1000, 0, null, 1));
        Long orderId = order(member, addToCart(member, product), coupon);
        assertThat(stock(product)).isEqualTo(49);

        mvc.perform(post("/api/orders/" + orderId + "/cancel").with(user(member())).with(csrf()))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/orders/" + orderId + "/cancel").with(user(member)).with(csrf()))
                .andExpect(status().isNoContent());
        mvc.perform(post("/api/orders/" + orderId + "/cancel").with(user(member)).with(csrf()))
                .andExpect(status().isConflict());

        assertThat(stock(product)).isEqualTo(50);
        assertThat(productRepository.findById(product.getId()).orElseThrow().getSalesCount()).isZero();
        assertThat(rankingController.ranking(RankingPeriod.DAILY, Category.TOP))
                .noneMatch(r -> r.product().id().equals(product.getId()) && r.sold() > 0);
        assertThat(orderService.get(member.getId(), orderId))
                .matches(o -> o.status() == OrderStatus.CANCELED && o.totalPrice() == 8990);
        // 돌려받은 쿠폰은 다시 쓸 수 있습니다.
        assertThat(couponService.mine(member.getId())).noneMatch(CouponService.MyCoupon::used);
        order(member, addToCart(member, product), coupon);
    }

    @Test
    void 동시에_취소해도_재고는_한_번만_돌아온다() throws Exception {
        LoginMember member = member();
        Product product = product();
        Long orderId = order(member, addToCart(member, product), null);
        Callable<?> cancel = () -> {
            orderService.cancel(member.getId(), orderId);
            return null;
        };
        assertThat(successes(List.of(cancel, cancel, cancel))).isEqualTo(1);
        assertThat(stock(product)).isEqualTo(50);
    }

    @Test
    void 취소한_주문으로는_리뷰를_쓸_수_없다() {
        LoginMember member = member();
        Product product = product();
        Long orderId = order(member, addToCart(member, product), null);
        assertThat(reviewService.mine(member.getId(), product.getId()).purchased()).isTrue();
        orderService.cancel(member.getId(), orderId);
        assertThatThrownBy(() -> reviewService.write(member.getId(), product.getId(), 5, "좋아요"))
                .isInstanceOf(ApiException.class);
    }

    private int stock(Product product) {
        return optionRepository.findById(product.getOptions().getFirst().getId()).orElseThrow().getStock();
    }

    private Long top(RankingPeriod period, Category category) {
        return rankingController.ranking(period, category).getFirst().product().id();
    }

    private long discount(LoginMember member, Long couponId) {
        Long memberCouponId = couponService.issue(member.getId(), couponId);
        var order = orderService.get(member.getId(), order(member, addToCart(member, product()), memberCouponId));
        assertThat(order.totalPrice() + order.discountPrice()).isEqualTo(9990);
        return order.discountPrice();
    }

    private Long coupon(DiscountType type, int value, int minOrderPrice, Integer maxDiscount, int quantity) {
        return couponRepository.save(Coupon.builder().name("테스트 쿠폰").discountType(type).discountValue(value)
                .minOrderPrice(minOrderPrice).maxDiscountPrice(maxDiscount).totalQuantity(quantity)
                .expiresAt(Instant.now().plus(Duration.ofDays(1))).build()).getId();
    }

    /** 동시에 실행하고 성공한 수를 셉니다. ApiException이 아닌 오류는 테스트 실패로 처리합니다. */
    private static int successes(List<Callable<?>> tasks) throws Exception {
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

    private Long addToCart(LoginMember member, Product product) {
        cartService.add(member.getId(), product.getOptions().getFirst().getId(), 1);
        return cartService.list(member.getId()).getFirst().id();
    }

    private Long order(LoginMember member, Long itemId, Long memberCouponId) {
        return orderService.place(member.getId(), Set.of(itemId), "테스터", "010-0000-0000", "서울시 테스트로 1",
                memberCouponId, 0, null);
    }

    private LoginMember member() {
        String email = UUID.randomUUID() + "@example.com";
        memberService.signUp(email, "test-pass-1", "테스터");
        return memberService.loadUserByUsername(email);
    }

    private Product product() {
        Brand brand = brandRepository.save(new Brand("테스트-" + UUID.randomUUID().toString().substring(0, 8)));
        Product product = Product.builder().brand(brand).name("테스트 상품").subCategory(SubCategory.TSHIRT)
                .description("테스트").listPrice(9990).discountRate(0).colorHex("#000000")
                .createdAt(Instant.now()).build();
        product.addOption("M", 50);
        return productRepository.save(product);
    }
}
