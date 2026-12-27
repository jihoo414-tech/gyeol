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
import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.member.MemberService;
import com.gyeol.shop.order.OrderService;
import com.gyeol.shop.order.OrderService.OrderLine;
import com.gyeol.shop.order.OrderStatus;
import com.gyeol.shop.order.ReturnReason;
import com.gyeol.shop.order.ReturnService;
import com.gyeol.shop.point.PointService;
import com.gyeol.shop.product.AdminProductService;
import com.gyeol.shop.product.AdminProductService.NewOption;
import com.gyeol.shop.product.AdminProductService.ProductForm;
import com.gyeol.shop.product.SubCategory;
import com.gyeol.shop.review.ReviewService;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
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
class PointTests {

    @Autowired MockMvc mvc;
    @Autowired MemberService memberService;
    @Autowired AdminProductService productService;
    @Autowired CartService cartService;
    @Autowired OrderService orderService;
    @Autowired TestShipping shipping;
    @Autowired ReturnService returnService;
    @Autowired ReviewService reviewService;
    @Autowired CouponService couponService;
    @Autowired CouponRepository couponRepository;
    @Autowired PointService pointService;
    @Autowired JdbcTemplate jdbc;

    /** 어떤 순서로 바뀌어도 잔액은 내역의 합계와 같아야 합니다. */
    @AfterEach
    void 잔액과_내역_합계가_같다() {
        assertThat(jdbc.queryForList("""
                select m.id from member m left join point_history h on h.member_id = m.id
                group by m.id, m.point_balance having m.point_balance <> coalesce(sum(h.amount), 0)
                """)).isEmpty();
    }

    @Test
    void 배송이_끝나면_결제_금액의_1퍼센트가_쌓인다() throws Exception {
        LoginMember buyer = member();
        Long orderId = order(buyer, product(9990), 2, null, 0);
        assertThat(balance(buyer)).isZero();
        assertThat(orderService.get(buyer.getId(), orderId).rewardPoints()).isEqualTo(199);

        deliver(orderId);
        assertThat(balance(buyer)).isEqualTo(199);
        mvc.perform(get("/api/points")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/points").param("page", "-1").with(user(buyer))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/points").with(user(buyer)))
                .andExpect(jsonPath("$.balance").value(199))
                .andExpect(jsonPath("$.history.items[0].type").value("ORDER_REWARD"))
                .andExpect(jsonPath("$.history.items[0].orderId").value(orderId));
    }

    @Test
    void 쿠폰을_뺀_금액에서_적립금을_쓰고_취소하면_돌려받는다() {
        LoginMember buyer = member();
        long before = earn(buyer, 500000);
        assertThat(before).isEqualTo(5000);
        Coupon coupon = couponRepository.save(Coupon.builder().name("적립금 쿠폰").discountType(DiscountType.FIXED)
                .discountValue(1000).totalQuantity(1).expiresAt(Instant.now().plusSeconds(3600)).build());

        Long orderId = order(buyer, product(10000), 1, couponService.issue(buyer.getId(), coupon.getId()), 3000);
        var order = orderService.get(buyer.getId(), orderId);
        assertThat(order.totalPrice()).isEqualTo(6000);
        assertThat(order.usedPoints()).isEqualTo(3000);
        assertThat(order.rewardPoints()).isEqualTo(60);
        assertThat(balance(buyer)).isEqualTo(2000);

        orderService.cancel(buyer.getId(), orderId);
        assertThat(balance(buyer)).isEqualTo(5000);
        assertThatThrownBy(() -> orderService.cancel(buyer.getId(), orderId)).isInstanceOf(ApiException.class);
        assertThat(balance(buyer)).isEqualTo(5000);
    }

    @Test
    void 리뷰_적립_내역에서_상품을_아직_파는지_안다() {
        LoginMember buyer = member();
        Long productId = product(10000);
        deliver(order(buyer, productId, 1, null, 0));
        reviewService.write(buyer.getId(), productId, 5, "좋아요");
        assertThat(pointService.get(buyer.getId(), 0).history().items())
                .extracting(PointService.HistoryResponse::productOnSale).containsExactly(true, false);

        productService.changeOnSale(productId, false);
        assertThat(pointService.get(buyer.getId(), 0).history().items())
                .extracting(PointService.HistoryResponse::productOnSale).containsExactly(false, false);
    }

    @Test
    void 잔액이나_결제_금액보다_많이_쓸_수_없다() throws Exception {
        LoginMember buyer = member();
        earn(buyer, 500000);
        Long productId = product(3000);
        assertThatThrownBy(() -> order(buyer, productId, 1, null, 3001)).hasMessageContaining("3,000원");
        Long itemId = cartService.list(buyer.getId()).getFirst().id();
        String body = """
                {"cartItemIds":[%d],"receiverName":"테스터","phone":"010-0000-0000","address":"서울","usedPoints":%d}""";
        for (var expected : List.of(List.of(-1, 400), List.of(5001, 409))) {
            mvc.perform(post("/api/orders").with(user(buyer)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                    .content(body.formatted(itemId, expected.get(0)))).andExpect(status().is(expected.get(1)));
        }
        assertThat(balance(buyer)).isEqualTo(5000);

        // 전액을 적립금으로 낼 수도 있고, 이때는 새로 쌓이지 않습니다.
        mvc.perform(post("/api/orders").with(user(buyer)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(body.formatted(itemId, 3000))).andExpect(status().isCreated());
        Long orderId = orderService.list(buyer.getId()).getFirst().id();
        deliver(orderId);
        assertThat(balance(buyer)).isEqualTo(2000);
        refund(buyer, orderId, 1);
        assertThat(balance(buyer)).isEqualTo(5000);
    }

    @Test
    void 나눠서_반품하면_쓴_적립금과_쌓인_적립금을_나눠_되돌린다() {
        LoginMember buyer = member();
        earn(buyer, 500000);
        Long orderId = order(buyer, product(9990), 3, null, 1000);
        deliver(orderId);
        // 결제 28,970원, 적립 289원
        assertThat(balance(buyer)).isEqualTo(4289);

        for (int i = 0; i < 3; i++) {
            refund(buyer, orderId, 1);
        }
        var returns = line(buyer, orderId).returns();
        assertThat(returns).extracting(ReturnService.ReturnResponse::refundPrice).containsExactly(9656L, 9656L, 9658L);
        assertThat(returns).extracting(ReturnService.ReturnResponse::refundPoints).containsExactly(333L, 333L, 334L);
        assertThat(returns).extracting(ReturnService.ReturnResponse::revokedPoints).containsExactly(97L, 96L, 96L);
        assertThat(balance(buyer)).isEqualTo(5000);
    }

    @Test
    void 반품을_신청하거나_거절하면_적립금이_그대로다() {
        LoginMember buyer = member();
        Long orderId = order(buyer, product(100000), 1, null, 0);
        deliver(orderId);
        Long id = returnService.request(buyer.getId(), orderId, line(buyer, orderId).id(), 1, ReturnReason.SIZE, null, null);
        assertThat(balance(buyer)).isEqualTo(1000);
        returnService.reject(id, "착용 흔적");
        assertThat(balance(buyer)).isEqualTo(1000);
    }

    @Test
    void 교환한_상품은_적립금을_되돌리지_않는다() {
        LoginMember buyer = member();
        earn(buyer, 500000);
        Long productId = productService.create(new ProductForm("소금창고", "적립-" + UUID.randomUUID(), SubCategory.TSHIRT, "설명",
                10000, 0, "#000000"), List.of(new NewOption("M", 10), new NewOption("L", 10)));
        Long orderId = order(buyer, productId, 2, null, 1000);
        deliver(orderId);
        reviewService.write(buyer.getId(), productId, 5, "좋아요");
        // 5,000원에서 1,000원을 쓰고, 구매 190원과 리뷰 500원이 쌓였습니다.
        assertThat(balance(buyer)).isEqualTo(4690);

        returnService.complete(returnService.request(buyer.getId(), orderId, line(buyer, orderId).id(), 1,
                ReturnReason.SIZE, null, "L"));
        assertThat(balance(buyer)).isEqualTo(4690);
        // 교환하지 않은 하나만 반품하면 절반만 돌려받고 되돌립니다.
        refund(buyer, orderId, 1);
        assertThat(balance(buyer)).isEqualTo(4690 + 500 - 95);
    }

    @Test
    void 이미_쓴_적립금을_되돌리면_잔액이_음수가_되고_채워질_때까지_못_쓴다() {
        LoginMember buyer = member();
        Long first = order(buyer, product(100000), 1, null, 0);
        deliver(first);
        order(buyer, product(5000), 1, null, 1000);
        refund(buyer, first, 1);
        assertThat(balance(buyer)).isEqualTo(-1000);
        assertThatThrownBy(() -> order(buyer, product(5000), 1, null, 1)).hasMessageContaining("0원");
    }

    @Test
    void 리뷰_적립은_배송이_끝난_뒤_상품마다_한_번만_쌓인다() {
        LoginMember buyer = member();
        // 구매 적립이 섞이지 않게 1%가 1원이 안 되는 가격으로 확인합니다.
        Long productId = product(40);
        Long canceled = order(buyer, productId, 1, null, 0);
        Long reviewId = reviewService.write(buyer.getId(), productId, 5, "좋아요");
        orderService.cancel(buyer.getId(), canceled);
        assertThat(balance(buyer)).isZero();

        // 배송 전에 쓴 리뷰는 배송이 끝날 때 쌓입니다.
        Long orderId = order(buyer, productId, 2, null, 0);
        deliver(orderId);
        assertThat(balance(buyer)).isEqualTo(500);
        deliver(order(buyer, productId, 1, null, 0));
        assertThat(balance(buyer)).isEqualTo(500);

        reviewService.delete(buyer.getId(), reviewId);
        assertThat(balance(buyer)).isZero();
        reviewService.write(buyer.getId(), productId, 4, "다시 써요");
        assertThat(balance(buyer)).isEqualTo(500);
    }

    @Test
    void 상품을_모두_반품하면_리뷰_적립도_되돌린다() {
        LoginMember buyer = member();
        Long productId = product(40);
        Long orderId = order(buyer, productId, 2, null, 0);
        deliver(orderId);
        reviewService.write(buyer.getId(), productId, 5, "좋아요");
        refund(buyer, orderId, 1);
        assertThat(balance(buyer)).isEqualTo(500);
        refund(buyer, orderId, 1);
        assertThat(balance(buyer)).isZero();
    }

    @Test
    void 두_주문에_동시에_써도_잔액을_넘지_않는다() throws Exception {
        LoginMember buyer = member();
        earn(buyer, 500000);
        Long first = addToCart(buyer, product(10000), 1);
        Long second = addToCart(buyer, product(10000), 1);
        assertThat(together(() -> place(buyer, first, null, 4000), () -> place(buyer, second, null, 4000))).isEqualTo(1);
        assertThat(balance(buyer)).isEqualTo(1000);
    }

    @Test
    void 리뷰_작성과_배송_완료가_겹쳐도_한_번만_쌓인다() throws Exception {
        for (int i = 0; i < 5; i++) {
            LoginMember buyer = member();
            Long productId = product(40);
            Long orderId = order(buyer, productId, 1, null, 0);
            shipping.changeStatus(orderId, OrderStatus.PREPARING);
            shipping.changeStatus(orderId, OrderStatus.SHIPPING);
            assertThat(together(() -> reviewService.write(buyer.getId(), productId, 5, "좋아요"), () -> {
                shipping.changeStatus(orderId, OrderStatus.DELIVERED);
                return null;
            })).isEqualTo(2);
            assertThat(balance(buyer)).isEqualTo(500);
        }
    }

    /** 동시에 실행하고 성공한 수를 돌려줍니다. */
    private static int together(Callable<?>... tasks) throws Exception {
        var start = new CyclicBarrier(tasks.length);
        try (var pool = Executors.newFixedThreadPool(tasks.length)) {
            var futures = List.of(tasks).stream().map(task -> pool.submit(() -> {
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

    private long balance(LoginMember member) {
        return pointService.get(member.getId(), 0).balance();
    }

    /** 상품을 사서 배송까지 끝내고 잔액을 돌려줍니다. */
    private long earn(LoginMember buyer, int price) {
        Long orderId = order(buyer, product(price), 1, null, 0);
        deliver(orderId);
        // 등급이 올라 적립률이 바뀌지 않도록 등급을 세는 기간보다 오래된 주문으로 만듭니다.
        jdbc.update("update orders set delivered_at = delivered_at - interval 7 month where id = ?", orderId);
        return balance(buyer);
    }

    private void refund(LoginMember buyer, Long orderId, int quantity) {
        returnService.complete(returnService.request(buyer.getId(), orderId, line(buyer, orderId).id(), quantity,
                ReturnReason.SIZE, null, null));
    }

    private OrderLine line(LoginMember buyer, Long orderId) {
        return orderService.get(buyer.getId(), orderId).items().getFirst();
    }

    private void deliver(Long orderId) {
        for (var next : List.of(OrderStatus.PREPARING, OrderStatus.SHIPPING, OrderStatus.DELIVERED)) {
            shipping.changeStatus(orderId, next);
        }
    }

    private Long order(LoginMember buyer, Long productId, int quantity, Long memberCouponId, long usedPoints) {
        return place(buyer, addToCart(buyer, productId, quantity), memberCouponId, usedPoints);
    }

    private Long place(LoginMember buyer, Long itemId, Long memberCouponId, long usedPoints) {
        return orderService.place(buyer.getId(), Set.of(itemId), "테스터", "010-0000-0000", "서울시 테스트로 1",
                memberCouponId, usedPoints, null);
    }

    private Long addToCart(LoginMember buyer, Long productId, int quantity) {
        cartService.add(buyer.getId(), productService.get(productId).options().getFirst().id(), quantity);
        return cartService.list(buyer.getId()).stream().filter(line -> line.productId().equals(productId))
                .findFirst().orElseThrow().id();
    }

    private Long product(int price) {
        return productService.create(new ProductForm("소금창고", "적립-" + UUID.randomUUID(), SubCategory.TSHIRT, "설명",
                price, 0, "#000000"), List.of(new NewOption("M", 10)));
    }

    private LoginMember member() {
        String email = UUID.randomUUID() + "@example.com";
        memberService.signUp(email, "test-pass-1", "테스터");
        return memberService.loadUserByUsername(email);
    }
}
