package com.gyeol.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.gyeol.shop.cart.CartService;
import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.coupon.Coupon;
import com.gyeol.shop.coupon.CouponRepository;
import com.gyeol.shop.coupon.CouponService;
import com.gyeol.shop.coupon.DiscountType;
import com.gyeol.shop.grade.GradeService;
import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.member.MemberGrade;
import com.gyeol.shop.member.MemberService;
import com.gyeol.shop.order.OrderService;
import com.gyeol.shop.order.OrderStatus;
import com.gyeol.shop.order.ReturnReason;
import com.gyeol.shop.order.ReturnService;
import com.gyeol.shop.product.*;
import java.time.Duration;
import java.time.Instant;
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

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class GradeTests {

    @Autowired MockMvc mvc;
    @Autowired MemberService memberService;
    @Autowired CartService cartService;
    @Autowired OrderService orderService;
    @Autowired TestShipping shipping;
    @Autowired ReturnService returnService;
    @Autowired CouponService couponService;
    @Autowired CouponRepository couponRepository;
    @Autowired GradeService gradeService;
    @Autowired BrandRepository brandRepository;
    @Autowired ProductRepository productRepository;
    @Autowired JdbcTemplate jdbc;

    @Test
    void 배송이_끝난_구매_금액으로_등급이_오른다() throws Exception {
        LoginMember member = member();
        mvc.perform(get("/api/grade")).andExpect(status().isUnauthorized());
        assertThat(gradeService.gradeOf(member.getId())).isEqualTo(MemberGrade.BRONZE);

        Long first = order(member, 199_990, 1);
        assertThat(gradeService.get(member.getId()).purchasePrice()).isZero();
        deliver(first);
        assertThat(gradeService.gradeOf(member.getId())).isEqualTo(MemberGrade.BRONZE);
        deliver(order(member, 10, 1));
        assertThat(gradeService.gradeOf(member.getId())).isEqualTo(MemberGrade.SILVER);
        deliver(order(member, 300_000, 1));
        assertThat(gradeService.gradeOf(member.getId())).isEqualTo(MemberGrade.GOLD);
        deliver(order(member, 500_000, 1));

        mvc.perform(get("/api/grade").with(user(member)))
                .andExpect(jsonPath("$.grade").value("PLATINUM"))
                .andExpect(jsonPath("$.purchasePrice").value(1_000_000))
                .andExpect(jsonPath("$.tiers.length()").value(4))
                .andExpect(jsonPath("$.tiers[1].minPurchasePrice").value(200_000));
        assertThat(gradeService.gradeOf(member().getId())).isEqualTo(MemberGrade.BRONZE);
    }

    @Test
    void 취소한_주문과_완료한_반품은_빼고_계산한다() {
        LoginMember member = member();
        orderService.cancel(member.getId(), order(member, 500_000, 1));
        assertThat(gradeService.get(member.getId()).purchasePrice()).isZero();

        Long orderId = order(member, 100_000, 5);
        deliver(orderId);
        Long itemId = orderService.get(member.getId(), orderId).items().getFirst().id();
        Long rejected = returnService.request(member.getId(), orderId, itemId, 1, ReturnReason.SIZE, null, null);
        returnService.reject(rejected, "사용한 흔적");
        Long returned = returnService.request(member.getId(), orderId, itemId, 1, ReturnReason.SIZE, null, null);
        // 신청만 하거나 거절된 반품은 등급에 영향을 주지 않습니다.
        assertThat(gradeService.gradeOf(member.getId())).isEqualTo(MemberGrade.GOLD);
        returnService.complete(returned);
        assertThat(gradeService.get(member.getId()))
                .matches(g -> g.grade() == MemberGrade.SILVER && g.purchasePrice() == 400_000);
    }

    @Test
    void 여섯_달이_지난_주문과_그_반품은_세지_않는다() {
        LoginMember member = member();
        Long old = order(member, 100_000, 5);
        deliver(old);
        Long itemId = orderService.get(member.getId(), old).items().getFirst().id();
        returnService.complete(returnService.request(member.getId(), old, itemId, 1, ReturnReason.SIZE, null, null));
        jdbc.update("update orders set delivered_at = delivered_at - interval 7 month where id = ?", old);
        assertThat(gradeService.get(member.getId()).purchasePrice()).isZero();
        deliver(order(member, 200_000, 1));
        assertThat(gradeService.get(member.getId()).purchasePrice()).isEqualTo(200_000);
    }

    @Test
    void 등급_쿠폰은_그_등급부터_받고_등급이_내려가도_쓸_수_있다() throws Exception {
        LoginMember member = member();
        Long couponId = couponRepository.save(Coupon.builder().name("골드 쿠폰").discountType(DiscountType.FIXED)
                .discountValue(1000).minOrderPrice(0).totalQuantity(10).minGrade(MemberGrade.GOLD)
                .expiresAt(Instant.now().plus(Duration.ofDays(1))).build()).getId();
        assertThat(locked(member.getId(), couponId)).isTrue();
        assertThat(locked(null, couponId)).isFalse();
        mvc.perform(post("/api/coupons/" + couponId + "/issue").with(user(member)).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("골드 등급부터 받을 수 있는 쿠폰입니다."));
        assertThat(couponRepository.findById(couponId).orElseThrow().getIssuedQuantity()).isZero();

        Long orderId = order(member, 500_000, 1);
        deliver(orderId);
        assertThat(locked(member.getId(), couponId)).isFalse();
        Long memberCouponId = couponService.issue(member.getId(), couponId);

        Long itemId = orderService.get(member.getId(), orderId).items().getFirst().id();
        returnService.complete(returnService.request(member.getId(), orderId, itemId, 1, ReturnReason.SIZE, null, null));
        assertThat(gradeService.gradeOf(member.getId())).isEqualTo(MemberGrade.BRONZE);
        cartService.add(member.getId(), product(10_000).getOptions().getFirst().getId(), 1);
        Long discounted = place(member, memberCouponId);
        assertThat(orderService.get(member.getId(), discounted).discountPrice()).isEqualTo(1000);
    }

    @Test
    void 관리자가_등급_쿠폰을_발행하고_등급을_비우면_모두가_받는다() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        memberService.createAdmin(email, "test-pass-1");
        LoginMember admin = memberService.loadUserByUsername(email);
        String body = "{\"name\":\"등급\",\"discountType\":\"FIXED\",\"discountValue\":1000,\"minOrderPrice\":0,"
                + "\"totalQuantity\":10,\"expiresAt\":\"2099-01-01T00:00:00Z\"%s}";
        for (var entry : List.of(List.of(",\"minGrade\":\"SILVER\"", "SILVER"), List.of("", "BRONZE"))) {
            mvc.perform(post("/api/admin/coupons").with(user(admin)).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content(body.formatted(entry.get(0))))
                    .andExpect(status().isCreated());
            mvc.perform(get("/api/admin/coupons").with(user(admin)))
                    .andExpect(jsonPath("$[0].coupon.minGrade").value(entry.get(1)));
        }
    }

    @Test
    void 적립금은_주문할_때의_등급으로_쌓인다() throws Exception {
        LoginMember member = member();
        Long first = order(member, 500_000, 1);
        Long second = order(member, 10_000, 1);
        assertThat(rewardPoints(member, first)).isEqualTo(5_000);
        deliver(first);

        // 등급이 오르기 전에 주문한 것은 배송이 나중에 끝나도 그때의 1%입니다.
        deliver(second);
        assertThat(rewardPoints(member, second)).isEqualTo(100);
        assertThat(rewardPoints(member, order(member, 10_000, 1))).isEqualTo(300);
        mvc.perform(get("/api/points").with(user(member)))
                .andExpect(jsonPath("$.rewardPercent").value(3))
                .andExpect(jsonPath("$.balance").value(5_100));
    }

    private long rewardPoints(LoginMember member, Long orderId) {
        return orderService.get(member.getId(), orderId).rewardPoints();
    }

    private boolean locked(Long memberId, Long couponId) {
        return couponService.available(memberId).stream().filter(c -> c.coupon().id().equals(couponId))
                .findFirst().orElseThrow().locked();
    }

    private void deliver(Long orderId) {
        for (var next : List.of(OrderStatus.PREPARING, OrderStatus.SHIPPING, OrderStatus.DELIVERED)) {
            shipping.changeStatus(orderId, next);
        }
    }

    private Long order(LoginMember member, int price, int quantity) {
        cartService.add(member.getId(), product(price).getOptions().getFirst().getId(), quantity);
        return place(member, null);
    }

    private Long place(LoginMember member, Long memberCouponId) {
        return orderService.place(member.getId(), Set.of(cartService.list(member.getId()).getFirst().id()),
                "테스터", "010-0000-0000", "서울시 테스트로 1", memberCouponId, 0, null);
    }

    private LoginMember member() {
        String email = UUID.randomUUID() + "@example.com";
        memberService.signUp(email, "test-pass-1", "테스터");
        return memberService.loadUserByUsername(email);
    }

    private Product product(int price) {
        Brand brand = brandRepository.save(new Brand("등급-" + UUID.randomUUID().toString().substring(0, 8)));
        Product product = Product.builder().brand(brand).name("등급 상품").subCategory(SubCategory.TSHIRT)
                .description("테스트").listPrice(price).discountRate(0).colorHex("#000000")
                .createdAt(Instant.now()).build();
        product.addOption("M", 50);
        return productRepository.save(product);
    }
}
