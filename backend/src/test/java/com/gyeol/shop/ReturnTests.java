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
import com.gyeol.shop.order.ReturnStatus;
import com.gyeol.shop.product.AdminProductService;
import com.gyeol.shop.product.AdminProductService.NewOption;
import com.gyeol.shop.product.AdminProductService.ProductForm;
import com.gyeol.shop.product.ProductRepository;
import com.gyeol.shop.product.SubCategory;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.function.IntFunction;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ReturnTests {

    @Autowired MockMvc mvc;
    @Autowired MemberService memberService;
    @Autowired AdminProductService productService;
    @Autowired CartService cartService;
    @Autowired OrderService orderService;
    @Autowired TestShipping shipping;
    @Autowired ReturnService returnService;
    @Autowired CouponService couponService;
    @Autowired CouponRepository couponRepository;
    @Autowired ProductRepository productRepository;
    @Autowired JdbcTemplate jdbc;

    @Test
    void 배송이_끝난_상품만_반품을_신청하고_상태를_본다() throws Exception {
        LoginMember buyer = member();
        Long productId = product(10000, 5);
        Long orderId = order(buyer, null, productId, 2);
        Long itemId = line(buyer, orderId).id();
        String url = "/api/orders/" + orderId + "/returns";
        String body = body(itemId, 1);

        mvc.perform(json(post(url), buyer, body)).andExpect(status().isConflict());
        deliver(orderId);
        assertThat(line(buyer, orderId).returnableQuantity()).isEqualTo(2);

        mvc.perform(post(url).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(json(post(url), member(), body)).andExpect(status().isNotFound());
        mvc.perform(json(post(url), buyer, body(999999L, 1))).andExpect(status().isNotFound());
        mvc.perform(json(post(url), buyer, body(itemId, 0))).andExpect(status().isBadRequest());
        mvc.perform(json(post(url), buyer, body(itemId, 3))).andExpect(status().isConflict());
        mvc.perform(json(post(url), buyer, body)).andExpect(status().isCreated());

        mvc.perform(get("/api/orders/" + orderId).with(user(buyer)))
                .andExpect(jsonPath("$.status").value("DELIVERED"))
                .andExpect(jsonPath("$.shipments[0].returnableUntil").isNotEmpty())
                .andExpect(jsonPath("$.items[0].returnableQuantity").value(1))
                .andExpect(jsonPath("$.items[0].returns[0].status").value("REQUESTED"))
                .andExpect(jsonPath("$.items[0].returns[0].refundPrice").value(10000));
        // 신청만으로는 재고가 돌아오지 않습니다.
        assertThat(stock(productId)).isEqualTo(3);
    }

    @Test
    void 기간이_지나면_신청할_수_없다() {
        LoginMember buyer = member();
        Long orderId = order(buyer, null, product(10000, 5), 1);
        deliver(orderId);
        Long itemId = line(buyer, orderId).id();
        jdbc.update("update shipment set delivered_at = delivered_at - interval 7 day where order_id = ?", orderId);

        assertThat(line(buyer, orderId).returnableQuantity()).isZero();
        assertThatThrownBy(() -> request(buyer, orderId, itemId, 1, ReturnReason.SIZE))
                .isInstanceOf(ApiException.class).hasMessageContaining("기간");
    }

    @Test
    void 완료하면_재고와_판매량을_되돌리고_한_번만_처리한다() throws Exception {
        LoginMember admin = admin();
        LoginMember buyer = member();
        Long productId = product(10000, 5);
        Long orderId = order(buyer, null, productId, 3);
        deliver(orderId);
        Long id = request(buyer, orderId, line(buyer, orderId).id(), 2, ReturnReason.CHANGE_OF_MIND);
        String url = "/api/admin/returns/" + id;

        mvc.perform(json(post(url + "/complete"), buyer, "{}")).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/returns").param("status", "REQUESTED").with(user(admin)))
                .andExpect(jsonPath("$.items[0].info.id").value(id))
                .andExpect(jsonPath("$.items[0].orderId").value(orderId));
        mvc.perform(json(post(url + "/complete"), admin, "{}")).andExpect(status().isNoContent());
        mvc.perform(json(post(url + "/complete"), admin, "{}")).andExpect(status().isConflict());
        mvc.perform(json(post(url + "/reject"), admin, "{\"reason\":\"늦음\"}")).andExpect(status().isConflict());
        mvc.perform(json(post("/api/admin/returns/999999/complete"), admin, "{}")).andExpect(status().isNotFound());

        assertThat(stock(productId)).isEqualTo(4);
        assertThat(productRepository.findById(productId).orElseThrow().getSalesCount()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select returned_quantity from order_item where order_id = ?",
                Integer.class, orderId)).isEqualTo(2);
        assertThat(line(buyer, orderId).returns().getFirst().status()).isEqualTo(ReturnStatus.COMPLETED);
    }

    @Test
    void 불량_상품은_재고로_되돌리지_않는다() {
        LoginMember buyer = member();
        Long productId = product(10000, 5);
        Long orderId = order(buyer, null, productId, 1);
        deliver(orderId);
        returnService.complete(request(buyer, orderId, line(buyer, orderId).id(), 1, ReturnReason.DEFECT));
        assertThat(stock(productId)).isEqualTo(4);
    }

    @Test
    void 거절하면_사유가_보이고_다시_신청할_수_있다() throws Exception {
        LoginMember admin = admin();
        LoginMember buyer = member();
        Long productId = product(10000, 5);
        Long orderId = order(buyer, null, productId, 1);
        deliver(orderId);
        Long itemId = line(buyer, orderId).id();
        String url = "/api/admin/returns/" + request(buyer, orderId, itemId, 1, ReturnReason.SIZE) + "/reject";

        mvc.perform(json(post(url), admin, "{\"reason\":\" \"}")).andExpect(status().isBadRequest());
        mvc.perform(json(post(url), admin, "{\"reason\":\"착용 흔적\"}")).andExpect(status().isNoContent());

        OrderLine line = line(buyer, orderId);
        assertThat(line.returns().getFirst().rejectReason()).isEqualTo("착용 흔적");
        assertThat(line.returnableQuantity()).isEqualTo(1);
        assertThat(stock(productId)).isEqualTo(4);
        request(buyer, orderId, itemId, 1, ReturnReason.SIZE);
    }

    @Test
    void 나눠서_모두_반품하면_환불_합계가_결제_금액과_같다() {
        LoginMember buyer = member();
        Coupon coupon = couponRepository.save(Coupon.builder().name("반품 쿠폰").discountType(DiscountType.FIXED)
                .discountValue(1000).totalQuantity(1).expiresAt(Instant.now().plusSeconds(3600)).build());
        Long orderId = order(buyer, couponService.issue(buyer.getId(), coupon.getId()), product(9990, 5), 3);
        deliver(orderId);
        Long itemId = line(buyer, orderId).id();

        Long rejected = request(buyer, orderId, itemId, 1, ReturnReason.SIZE);
        returnService.reject(rejected, "다시 신청해 주세요.");
        for (int i = 0; i < 3; i++) {
            request(buyer, orderId, itemId, 1, ReturnReason.SIZE);
        }

        var refunds = line(buyer, orderId).returns().stream().filter(r -> r.status() == ReturnStatus.REQUESTED)
                .map(ReturnService.ReturnResponse::refundPrice).toList();
        assertThat(refunds).containsExactly(9656L, 9656L, 9658L);
        assertThat(orderService.get(buyer.getId(), orderId).totalPrice()).isEqualTo(28970);
        // 쓴 쿠폰은 반품해도 돌아오지 않습니다.
        assertThat(couponService.mine(buyer.getId()).getFirst().used()).isTrue();
    }

    @Test
    void 금액이_커도_환불액이_넘치지_않는다() {
        LoginMember buyer = member();
        Long orderId = order(buyer, null, product(100_000_000, 99), 99);
        deliver(orderId);
        Long itemId = line(buyer, orderId).id();

        returnService.complete(request(buyer, orderId, itemId, 98, ReturnReason.SIZE));
        returnService.complete(request(buyer, orderId, itemId, 1, ReturnReason.SIZE));

        assertThat(line(buyer, orderId).returns()).extracting(ReturnService.ReturnResponse::refundPrice)
                .containsExactly(9_800_000_000L, 100_000_000L);
    }

    @Test
    void 판매가가_0원인_상품은_0원으로_나눠_반품한다() {
        LoginMember buyer = member();
        Long productId = product(10000, 5);
        // 등록을 막기 전에 만들어진 상품입니다.
        jdbc.update("update product set sale_price = 0 where id = ?", productId);
        Long orderId = order(buyer, null, productId, 2);
        deliver(orderId);

        returnService.complete(request(buyer, orderId, line(buyer, orderId).id(), 1, ReturnReason.SIZE));
        assertThat(line(buyer, orderId).returns().getFirst().refundPrice()).isZero();
    }

    @Test
    void 동시에_신청하거나_처리해도_수량을_넘기지_않는다() throws Exception {
        LoginMember buyer = member();
        Long productId = product(10000, 5);
        Long orderId = order(buyer, null, productId, 2);
        deliver(orderId);
        Long itemId = line(buyer, orderId).id();

        assertThat(together(4, i -> () -> request(buyer, orderId, itemId, 1, ReturnReason.SIZE))).isEqualTo(2);
        var ids = line(buyer, orderId).returns().stream().map(ReturnService.ReturnResponse::id).toList();
        // 서로 다른 반품 두 건을 두 번씩 동시에 완료합니다.
        assertThat(together(4, i -> () -> {
            returnService.complete(ids.get(i % 2));
            return null;
        })).isEqualTo(2);

        assertThat(stock(productId)).isEqualTo(5);
        assertThat(jdbc.queryForObject("select returned_quantity from order_item where id = ?",
                Integer.class, itemId)).isEqualTo(2);
    }

    @Test
    void 교환하면_새_사이즈는_신청할_때_빠지고_원래_사이즈는_완료할_때_돌아온다() throws Exception {
        LoginMember admin = admin();
        LoginMember buyer = member();
        Long productId = twoSizes(5, 2);
        Long orderId = order(buyer, null, productId, 2);
        Long itemId = line(buyer, orderId).id();
        String url = "/api/orders/" + orderId + "/returns";

        mvc.perform(json(post(url), buyer, exchangeBody(itemId, 1, "L"))).andExpect(status().isConflict());
        deliver(orderId);
        mvc.perform(json(post(url), buyer, exchangeBody(itemId, 1, ""))).andExpect(status().isBadRequest());
        mvc.perform(json(post(url), buyer, exchangeBody(itemId, 1, "M"))).andExpect(status().isConflict());
        mvc.perform(json(post(url), buyer, exchangeBody(itemId, 1, "XL"))).andExpect(status().isNotFound());
        mvc.perform(json(post(url), buyer, exchangeBody(itemId, 3, "L"))).andExpect(status().isConflict());
        assertThat(stocks(productId)).containsExactly(3, 2);
        mvc.perform(json(post(url), buyer, exchangeBody(itemId, 1, "L"))).andExpect(status().isCreated());
        assertThat(stocks(productId)).containsExactly(3, 1);

        var info = line(buyer, orderId).returns().getFirst();
        assertThat(info.exchangeSize()).isEqualTo("L");
        assertThat(info.refundPrice()).isZero();
        assertThat(line(buyer, orderId).returnableQuantity()).isEqualTo(1);

        mvc.perform(get("/api/admin/returns").param("status", "REQUESTED").with(user(admin)))
                .andExpect(jsonPath("$.items[0].size").value("M"))
                .andExpect(jsonPath("$.items[0].info.exchangeSize").value("L"));
        mvc.perform(json(post("/api/admin/returns/" + info.id() + "/complete"), admin, "{}"))
                .andExpect(status().isNoContent());
        assertThat(stocks(productId)).containsExactly(4, 1);
        // 팔린 수량은 그대로입니다.
        assertThat(productRepository.findById(productId).orElseThrow().getSalesCount()).isEqualTo(2);
        assertThat(jdbc.queryForObject("select returned_quantity from order_item where id = ?",
                Integer.class, itemId)).isZero();
    }

    @Test
    void 교환을_거절하면_잡아_둔_재고를_풀고_불량_교환은_원래_재고로_돌리지_않는다() {
        LoginMember buyer = member();
        Long productId = twoSizes(5, 2);
        Long orderId = order(buyer, null, productId, 1);
        deliver(orderId);
        Long itemId = line(buyer, orderId).id();

        returnService.reject(exchange(buyer, orderId, itemId, ReturnReason.SIZE), "착용 흔적");
        assertThat(stocks(productId)).containsExactly(4, 2);
        assertThat(line(buyer, orderId).returnableQuantity()).isEqualTo(1);

        returnService.complete(exchange(buyer, orderId, itemId, ReturnReason.DEFECT));
        assertThat(stocks(productId)).containsExactly(4, 1);
    }

    @Test
    void 교환한_상품의_금액은_남은_상품을_반품해도_환불하지_않는다() {
        LoginMember buyer = member();
        Coupon coupon = couponRepository.save(Coupon.builder().name("교환 쿠폰").discountType(DiscountType.FIXED)
                .discountValue(1000).totalQuantity(1).expiresAt(Instant.now().plusSeconds(3600)).build());
        Long orderId = order(buyer, couponService.issue(buyer.getId(), coupon.getId()), twoSizes(5, 2), 2);
        deliver(orderId);
        Long itemId = line(buyer, orderId).id();

        exchange(buyer, orderId, itemId, ReturnReason.SIZE);
        request(buyer, orderId, itemId, 1, ReturnReason.CHANGE_OF_MIND);

        assertThat(line(buyer, orderId).returns()).extracting(ReturnService.ReturnResponse::refundPrice)
                .containsExactly(0L, 9500L);
        assertThat(line(buyer, orderId).returnableQuantity()).isZero();
    }

    @Test
    void 마지막_재고로_동시에_교환해도_한_명만_신청된다() throws Exception {
        Long productId = twoSizes(5, 1);
        record Delivered(LoginMember buyer, Long orderId, Long itemId) {
        }
        var orders = IntStream.range(0, 3).mapToObj(i -> {
            LoginMember buyer = member();
            Long orderId = order(buyer, null, productId, 1);
            deliver(orderId);
            return new Delivered(buyer, orderId, line(buyer, orderId).id());
        }).toList();

        assertThat(together(3, i -> () -> exchange(orders.get(i).buyer(), orders.get(i).orderId(),
                orders.get(i).itemId(), ReturnReason.SIZE))).isEqualTo(1);
        assertThat(stocks(productId)).containsExactly(2, 0);
    }

    /** 동시에 실행하고 성공한 수를 돌려줍니다. */
    private static int together(int count, IntFunction<Callable<?>> tasks) throws Exception {
        var start = new CyclicBarrier(count);
        try (var pool = Executors.newFixedThreadPool(count)) {
            var futures = IntStream.range(0, count).mapToObj(i -> pool.submit(() -> {
                start.await();
                try {
                    tasks.apply(i).call();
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

    private static String body(Long itemId, int quantity) {
        return "{\"orderItemId\":%d,\"quantity\":%d,\"reason\":\"SIZE\",\"detail\":\"작아요\"}".formatted(itemId, quantity);
    }

    private Long request(LoginMember buyer, Long orderId, Long itemId, int quantity, ReturnReason reason) {
        return returnService.request(buyer.getId(), orderId, itemId, quantity, reason, null, null);
    }

    private static String exchangeBody(Long itemId, int quantity, String size) {
        return "{\"orderItemId\":%d,\"quantity\":%d,\"reason\":\"SIZE\",\"exchangeSize\":\"%s\"}"
                .formatted(itemId, quantity, size);
    }

    /** 한 개를 L로 바꿉니다. */
    private Long exchange(LoginMember buyer, Long orderId, Long itemId, ReturnReason reason) {
        return returnService.request(buyer.getId(), orderId, itemId, 1, reason, null, "L");
    }

    private OrderLine line(LoginMember buyer, Long orderId) {
        return orderService.get(buyer.getId(), orderId).items().getFirst();
    }

    private void deliver(Long orderId) {
        for (var next : List.of(OrderStatus.PREPARING, OrderStatus.SHIPPING, OrderStatus.DELIVERED)) {
            shipping.changeStatus(orderId, next);
        }
    }

    private Long order(LoginMember buyer, Long memberCouponId, Long productId, int quantity) {
        cartService.add(buyer.getId(), productService.get(productId).options().getFirst().id(), quantity);
        return orderService.place(buyer.getId(), Set.of(cartService.list(buyer.getId()).getFirst().id()),
                "테스터", "010-0000-0000", "서울시 테스트로 1", memberCouponId, 0, null);
    }

    private Long product(int price, int stock) {
        return productService.create(new ProductForm("소금창고", "반품-" + UUID.randomUUID(), SubCategory.TSHIRT, "설명",
                price, 0, "#000000"), List.of(new NewOption("M", stock)));
    }

    /** 10,000원짜리 M, L 상품 */
    private Long twoSizes(int medium, int large) {
        Long id = product(10000, medium);
        productService.addOption(id, "L", large);
        return id;
    }

    private List<Integer> stocks(Long productId) {
        return productService.get(productId).options().stream().map(o -> o.stock()).toList();
    }

    private int stock(Long productId) {
        return productService.get(productId).options().getFirst().stock();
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
