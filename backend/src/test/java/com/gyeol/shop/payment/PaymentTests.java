package com.gyeol.shop.payment;

import static com.gyeol.shop.payment.FakeToss.Fault.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.gyeol.shop.TestcontainersConfiguration;
import com.gyeol.shop.cart.CartService;
import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.coupon.Coupon;
import com.gyeol.shop.coupon.CouponRepository;
import com.gyeol.shop.coupon.CouponService;
import com.gyeol.shop.coupon.DiscountType;
import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.member.MemberService;
import com.gyeol.shop.order.OrderController.OrderRequest;
import com.gyeol.shop.order.OrderService;
import com.gyeol.shop.order.OrderStatus;
import com.gyeol.shop.order.ReturnReason;
import com.gyeol.shop.order.ReturnService;
import com.gyeol.shop.payment.PaymentStore.PaymentState;
import com.gyeol.shop.product.*;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** 예약 작업이 끼어들지 않게 간격을 길게 두고 직접 부릅니다. */
@Import({TestcontainersConfiguration.class, PaymentTests.TossConfiguration.class})
@SpringBootTest(properties = {"app.payment.toss.client-key=test_ck_fake", "app.payment.toss.secret-key=test_sk_fake",
        "app.payment.poll-interval=1h"})
@AutoConfigureMockMvc
class PaymentTests {

    private static final long PRICE = 9000;

    @Autowired MockMvc mvc;
    @Autowired FakeToss toss;
    @Autowired PaymentService paymentService;
    @Autowired RefundDispatcher refundDispatcher;
    @Autowired RefundService refundService;
    @Autowired MemberService memberService;
    @Autowired CartService cartService;
    @Autowired OrderService orderService;
    @Autowired ReturnService returnService;
    @Autowired CouponService couponService;
    @Autowired CouponRepository couponRepository;
    @Autowired BrandRepository brandRepository;
    @Autowired ProductRepository productRepository;
    @Autowired ProductOptionRepository optionRepository;
    @Autowired JdbcTemplate jdbc;

    @TestConfiguration(proxyBeanMethods = false)
    static class TossConfiguration {
        @Bean
        FakeToss fakeToss() {
            return new FakeToss();
        }

        @Bean
        DynamicPropertyRegistrar tossProperties(FakeToss toss) {
            return registry -> registry.add("app.payment.toss.api-url", toss::url);
        }
    }

    @BeforeEach
    void reset() {
        toss.reset();
    }

    @Test
    void 승인되면_주문이_끝나고_새로고침해도_한_번만_결제된다() throws Exception {
        Checkout c = checkout(option(5), 2);
        assertThat(stock(c)).as("결제창만 열었을 때는 재고를 잡지 않는다").isEqualTo(5);

        for (int i = 0; i < 2; i++) {
            mvc.perform(json(post("/api/payments/confirm"), c.buyer, """
                            {"paymentKey":"%s","orderUid":"%s","amount":18000}""".formatted(c.paymentKey, c.orderUid)))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PAID"));
        }
        Long orderId = state(c).orderId();
        assertThat(orderStatus(c.buyer, orderId)).isEqualTo(OrderStatus.PAID);
        assertThat(stock(c)).isEqualTo(3);
        assertThat(cartService.list(c.buyer.getId())).isEmpty();
        assertThat(toss.confirmCalls).hasValue(1);
        assertThat(jdbc.queryForObject("select checkout from payment where order_uid = ?", String.class, c.orderUid))
                .as("주소가 든 주문서는 남기지 않는다").isNull();
        mvc.perform(get("/api/payments/orders/" + orderId).with(user(c.buyer)))
                .andExpect(jsonPath("$.method").value("카드")).andExpect(jsonPath("$.refunds").isEmpty());
        mvc.perform(get("/api/payments/orders/" + orderId).with(user(member()))).andExpect(status().isNotFound());
        mvc.perform(get("/api/payments/" + c.orderUid).with(user(member()))).andExpect(status().isNotFound());
    }

    @Test
    void 동시에_여러_번_승인을_요청해도_주문은_하나다() throws Exception {
        Checkout c = checkout(option(5), 1);
        List<Callable<PaymentState>> tasks = IntStream.range(0, 8).<Callable<PaymentState>>mapToObj(i -> () -> confirm(c)).toList();
        try (var pool = Executors.newFixedThreadPool(8)) {
            for (var future : pool.invokeAll(tasks)) {
                assertThat(future.get().status()).isIn(PaymentStatus.CONFIRMING, PaymentStatus.PAID);
            }
        }
        assertThat(state(c).status()).isEqualTo(PaymentStatus.PAID);
        assertThat(orderService.list(c.buyer.getId())).hasSize(1);
        assertThat(stock(c)).isEqualTo(4);
        assertThat(toss.confirmCalls).hasValue(1);
    }

    @Test
    void 결제창에_있는_사이_품절되면_승인을_요청하지_않는다() {
        Long optionId = option(1);
        Checkout slow = checkout(optionId, 1);
        Checkout fast = checkout(optionId, 1);
        assertThat(confirm(fast).status()).isEqualTo(PaymentStatus.PAID);

        assertThatThrownBy(() -> confirm(slow)).isInstanceOf(ApiException.class).hasMessageContaining("재고");
        assertThat(toss.confirmCalls).hasValue(1);
        assertThat(toss.payment(slow.paymentKey).status).as("돈이 빠져나가지 않는다").isEqualTo("IN_PROGRESS");
        assertThat(cartService.list(slow.buyer.getId())).hasSize(1);
    }

    @Test
    void 결제하는_사이_타임세일이_끝나도_결제창에서_본_가격으로_결제한다() {
        Long optionId = option(5);
        timeSale(optionId, -60, 3600);
        LoginMember buyer = member();
        cartService.add(buyer.getId(), optionId, 1);
        Checkout c = prepare(buyer, optionId, 5000, null, 0);

        timeSale(optionId, -60, 0);
        assertThat(confirm(c).status()).isEqualTo(PaymentStatus.PAID);
        assertThat(orderService.list(buyer.getId()).getFirst().totalPrice()).isEqualTo(5000);
        assertThat(toss.payment(c.paymentKey).status).isEqualTo("DONE");

        // 세일이 끝난 뒤에 여는 결제창은 평소 가격입니다.
        cartService.add(buyer.getId(), optionId, 1);
        assertThatThrownBy(() -> prepare(buyer, optionId, 5000, null, 0)).hasMessageContaining("가격이 바뀌었습니다");
        assertThat(confirm(prepare(buyer, optionId, PRICE, null, 0)).status()).isEqualTo(PaymentStatus.PAID);
    }

    @Test
    void 타임세일이_끝나고_십_분이_지나면_결제하지_않고_알린다() {
        Long optionId = option(5);
        timeSale(optionId, -3600, 3600);
        LoginMember buyer = member();
        cartService.add(buyer.getId(), optionId, 1);
        Checkout c = prepare(buyer, optionId, 5000, null, 0);

        jdbc.update("update payment set created_at = utc_timestamp(6) - interval 20 minute where order_uid = ?", c.orderUid);
        timeSale(optionId, -3600, -601);
        assertThatThrownBy(() -> confirm(c)).isInstanceOf(ApiException.class).hasMessageContaining("가격이 바뀌었습니다");
        assertThat(toss.confirmCalls).as("돈이 빠져나가지 않는다").hasValue(0);
        assertThat(stock(c)).isEqualTo(5);
        assertThat(cartService.list(buyer.getId())).hasSize(1);
    }

    @Test
    void 결제하는_사이_타임세일이_시작되면_비싼_값으로_결제하지_않는다() {
        Checkout c = checkout(option(5), 1);
        timeSale(c.optionId, 0, 3600);
        assertThatThrownBy(() -> confirm(c)).isInstanceOf(ApiException.class).hasMessageContaining("가격이 바뀌었습니다");
        assertThat(toss.confirmCalls).hasValue(0);
        assertThat(confirm(prepare(c.buyer, c.optionId, 5000, null, 0)).status()).isEqualTo(PaymentStatus.PAID);
    }

    @Test
    void 주소창의_금액을_고치면_승인하지_않는다() {
        Checkout c = checkout(option(5), 1);
        assertThatThrownBy(() -> paymentService.confirm(c.buyer.getId(), c.orderUid, c.paymentKey, 100))
                .isInstanceOf(ApiException.class);
        assertThat(toss.confirmCalls).hasValue(0);
        assertThat(stock(c)).isEqualTo(5);
    }

    @Test
    void 이미_끝난_다른_결제의_번호로는_주문할_수_없다() {
        Checkout paid = checkout(option(5), 1);
        confirm(paid);
        Checkout c = checkout(option(5), 1);

        assertThat(paymentService.confirm(c.buyer.getId(), c.orderUid, paid.paymentKey, PRICE).status())
                .isEqualTo(PaymentStatus.FAILED);
        assertThat(stock(c)).isEqualTo(5);
    }

    @Test
    void 카드가_거절되면_재고와_쿠폰과_적립금과_장바구니를_되돌린다() throws Exception {
        LoginMember buyer = member();
        Long optionId = option(5);
        jdbc.update("update member set point_balance = 500 where id = ?", buyer.getId());
        Long couponId = couponRepository.save(Coupon.builder().name("테스트 쿠폰")
                .discountType(DiscountType.FIXED).discountValue(1000).totalQuantity(10)
                .expiresAt(Instant.now().plusSeconds(3600)).build()).getId();
        Long myCouponId = couponService.issue(buyer.getId(), couponId);
        cartService.add(buyer.getId(), optionId, 1);
        Checkout c = prepare(buyer, optionId, PRICE - 1500, myCouponId, 500);

        toss.confirmFaults.add(REJECT);
        PaymentState state = confirm(c);

        assertThat(state.status()).isEqualTo(PaymentStatus.FAILED);
        assertThat(state.message()).contains("한도초과");
        assertThat(orderStatus(buyer, state.orderId())).isEqualTo(OrderStatus.PAYMENT_FAILED);
        assertThat(stock(c)).isEqualTo(5);
        assertThat(jdbc.queryForObject("select point_balance from member where id = ?", Long.class, buyer.getId())).isEqualTo(500);
        assertThat(couponService.mine(buyer.getId()).getFirst().used()).isFalse();
        assertThat(cartService.list(buyer.getId())).singleElement()
                .satisfies(line -> assertThat(line.quantity()).isEqualTo(1));
        mvc.perform(json(post("/api/orders/" + state.orderId() + "/cancel"), buyer, "")).andExpect(status().isConflict());

        // 되돌아온 장바구니로 바로 다시 결제할 수 있습니다.
        Checkout again = prepare(buyer, optionId, PRICE - 1500, myCouponId, 500);
        assertThat(confirm(again).status()).isEqualTo(PaymentStatus.PAID);
    }

    @Test
    void 승인됐는데_응답이_끊기면_바로_조회해서_끝낸다() {
        Checkout c = checkout(option(5), 1);
        toss.confirmFaults.add(DROP_AFTER);
        assertThat(confirm(c).status()).isEqualTo(PaymentStatus.PAID);
    }

    @Test
    void 응답도_조회도_안_되면_주문을_잡아_두고_나중에_확인한다() throws Exception {
        Checkout c = checkout(option(5), 1);
        toss.confirmFaults.add(DROP_AFTER);
        toss.findFaults.add(ERROR_BEFORE);
        PaymentState state = confirm(c);
        assertThat(state.status()).isEqualTo(PaymentStatus.CONFIRMING);
        assertThat(orderStatus(c.buyer, state.orderId())).isEqualTo(OrderStatus.PAYMENT_PENDING);
        assertThat(stock(c)).isEqualTo(4);
        assertThatThrownBy(() -> orderService.cancel(c.buyer.getId(), state.orderId()))
                .isInstanceOf(ApiException.class).hasMessageContaining("확인하고 있습니다");
        assertThat(orderService.listShipments(brandId(c), null, 0).items()).as("브랜드에는 결제한 주문만 보인다").isEmpty();

        paymentService.settleDue();
        assertThat(state(c).status()).as("아직 확인할 때가 아니다").isEqualTo(PaymentStatus.CONFIRMING);
        settleNow();
        assertThat(state(c).status()).isEqualTo(PaymentStatus.PAID);
        assertThat(toss.confirmCalls).as("다시 승인하지 않고 조회로 끝낸다").hasValue(1);
        assertThat(orderService.listShipments(brandId(c), null, 0).items()).hasSize(1);
    }

    @Test
    void 승인되지_않은_채_오류가_나면_다시_승인을_요청한다() {
        Checkout c = checkout(option(5), 1);
        toss.confirmFaults.add(ERROR_BEFORE);
        assertThat(confirm(c).status()).isEqualTo(PaymentStatus.CONFIRMING);
        settleNow();
        assertThat(state(c).status()).isEqualTo(PaymentStatus.PAID);
        assertThat(toss.confirmCalls).hasValue(2);
    }

    @Test
    void 끝내_승인되지_않고_만료되면_되돌린다() {
        Checkout c = checkout(option(5), 1);
        toss.confirmFaults.add(ERROR_BEFORE);
        confirm(c);
        toss.payment(c.paymentKey).status = "EXPIRED";
        settleNow();
        assertThat(state(c).status()).isEqualTo(PaymentStatus.FAILED);
        assertThat(stock(c)).isEqualTo(5);
        assertThat(cartService.list(c.buyer.getId())).hasSize(1);
    }

    @Test
    void 키가_틀리면_주문을_되돌리되_앞서_승인됐을_수_있으면_기다린다() {
        Checkout first = checkout(option(5), 1);
        toss.confirmFaults.add(BAD_KEY);
        PaymentState state = confirm(first);
        assertThat(state.status()).isEqualTo(PaymentStatus.FAILED);
        assertThat(state.message()).contains("결제 설정").doesNotContain("시크릿");

        Checkout second = checkout(option(5), 1);
        toss.confirmFaults.addAll(List.of(DROP_AFTER, BAD_KEY));
        toss.findFaults.addAll(List.of(ERROR_BEFORE, BAD_KEY));
        confirm(second);
        settleNow();
        assertThat(state(second).status()).isEqualTo(PaymentStatus.CONFIRMING);
        settleNow();
        assertThat(state(second).status()).isEqualTo(PaymentStatus.PAID);
    }

    @Test
    void 주문을_취소하면_한_번만_환불한다() throws Exception {
        Checkout c = checkout(option(5), 2);
        Long orderId = confirm(c).orderId();
        orderService.cancel(c.buyer.getId(), orderId);
        assertThat(toss.payment(c.paymentKey).canceled).as("커밋한 뒤에 따로 요청한다").isZero();

        // 환불은 됐는데 응답이 끊겨도 다음번에 취소 금액을 보고 끝냅니다.
        toss.cancelFaults.add(DROP_AFTER);
        refundDispatcher.refundDue();
        assertThat(refund(orderId).status()).isEqualTo(RefundStatus.PENDING);
        refundNow();
        assertThat(refund(orderId).status()).isEqualTo(RefundStatus.DONE);
        assertThat(toss.payment(c.paymentKey).canceled).isEqualTo(18000);
        mvc.perform(get("/api/payments/orders/" + orderId).with(user(c.buyer)))
                .andExpect(jsonPath("$.refunds[0].amount").value(18000))
                .andExpect(jsonPath("$.refunds[0].status").value("DONE"));
    }

    @Test
    void 나눠서_반품하면_그만큼씩_환불하고_앞의_환불이_끝난_다음에_한다() {
        Checkout c = checkout(option(5), 3);
        Long orderId = confirm(c).orderId();
        for (var step : List.of(OrderStatus.PREPARING, OrderStatus.SHIPPING, OrderStatus.DELIVERED)) {
            orderService.changeStatus(orderId, step);
        }
        Long itemId = orderService.get(c.buyer.getId(), orderId).items().getFirst().id();
        for (int quantity : new int[]{1, 2}) {
            returnService.complete(returnService.request(
                    c.buyer.getId(), orderId, itemId, quantity, ReturnReason.SIZE, null, null));
        }
        toss.cancelFaults.add(ERROR_BEFORE);
        refundDispatcher.refundDue();
        assertThat(toss.payment(c.paymentKey).canceled).isZero();
        refundNow();
        assertThat(toss.payment(c.paymentKey).canceled).isEqualTo(27000);
        assertThat(refundService.listByOrder(orderId)).extracting(RefundService.RefundResponse::status)
                .containsExactly(RefundStatus.DONE, RefundStatus.DONE);
    }

    @Test
    void 거절된_환불은_멈추고_관리자가_다시_시도한다() throws Exception {
        LoginMember admin = member();
        jdbc.update("update member set role = 'ADMIN' where id = ?", admin.getId());
        admin = memberService.loadUserByUsername(admin.getUsername());
        Checkout c = checkout(option(5), 1);
        Long orderId = confirm(c).orderId();
        orderService.cancel(c.buyer.getId(), orderId);
        toss.cancelFaults.add(REJECT);
        refundDispatcher.refundDue();
        assertThat(refund(orderId).status()).isEqualTo(RefundStatus.FAILED);

        String url = "/api/admin/refunds/" + refund(orderId).id() + "/retry";
        mvc.perform(json(post(url), c.buyer, "")).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/refunds").param("status", "FAILED").with(user(admin)))
                .andExpect(jsonPath("$.items[0].orderId").value(orderId));
        mvc.perform(json(post(url), admin, "")).andExpect(status().isNoContent());
        mvc.perform(json(post(url), admin, "")).andExpect(status().isConflict());
        refundDispatcher.refundDue();
        assertThat(refund(orderId).status()).isEqualTo(RefundStatus.DONE);
        assertThat(toss.payment(c.paymentKey).canceled).isEqualTo(PRICE);
    }

    @Test
    void 결제를_건너뛰고_주문할_수_없다() throws Exception {
        LoginMember buyer = member();
        cartService.add(buyer.getId(), option(5), 1);
        Long itemId = cartService.list(buyer.getId()).getFirst().id();
        String body = """
                {"cartItemIds":[%d],"receiverName":"테스터","phone":"010-0000-0000","address":"서울시","usedPoints":%d%s}""";
        mvc.perform(json(post("/api/orders"), buyer, body.formatted(itemId, 0, ""))).andExpect(status().isConflict());
        mvc.perform(json(post("/api/orders"), buyer, body.formatted(itemId, 0, ",\"expectedPrice\":9000")))
                .andExpect(status().isConflict());
        mvc.perform(json(post("/api/orders"), buyer, body.formatted(itemId, 0, ",\"expectedPrice\":0")))
                .andExpect(status().isConflict());
        mvc.perform(json(post("/api/payments"), buyer, body.formatted(itemId, 0, ",\"expectedPrice\":50")))
                .andExpect(status().isConflict());
        mvc.perform(json(post("/api/payments"), buyer, body.formatted(itemId, 0, ",\"expectedPrice\":8000")))
                .andExpect(status().isConflict());
        assertThat(orderService.list(buyer.getId())).isEmpty();

        // 적립금으로 모두 낸 주문은 결제할 것이 없습니다.
        jdbc.update("update member set point_balance = 9000 where id = ?", buyer.getId());
        mvc.perform(json(post("/api/orders"), buyer, body.formatted(itemId, 9000, ",\"expectedPrice\":0")))
                .andExpect(status().isCreated());
        orderService.cancel(buyer.getId(), orderService.list(buyer.getId()).getFirst().id());
        assertThat(jdbc.queryForObject("select count(*) from payment where member_id = ?", Long.class, buyer.getId())).isZero();
    }

    @Test
    void 결제창을_열기_전에_확인만_하고_아무것도_바꾸지_않는다() {
        LoginMember buyer = member();
        Long optionId = option(1);
        cartService.add(buyer.getId(), optionId, 1);
        var request = request(cartService.list(buyer.getId()).getFirst().id(), PRICE, null, 0);
        paymentService.prepare(buyer.getId(), request);
        paymentService.prepare(buyer.getId(), request);
        assertThat(cartService.list(buyer.getId())).hasSize(1);
        assertThat(orderService.list(buyer.getId())).isEmpty();
        jdbc.update("update product_option set stock = 0 where id = ?", optionId);
        assertThatThrownBy(() -> paymentService.prepare(buyer.getId(), request)).isInstanceOf(ApiException.class);
    }

    @ParameterizedTest
    @CsvSource({"live_ck_a,live_sk_a", "test_ck_a,live_sk_a", "test_ck_a,''", "'',test_sk_a", "test_gck_a,test_gsk_a",
            "test_sk_a,test_ck_a"})
    void 라이브_키나_짝이_맞지_않는_키로는_켜지지_않는다(String clientKey, String secretKey) {
        assertThatThrownBy(() -> new TossSettings(clientKey, secretKey)).isInstanceOf(IllegalStateException.class)
                .hasMessageNotContaining("sk_a");
    }

    private record Checkout(LoginMember buyer, Long optionId, String orderUid, String paymentKey, long amount) {
    }

    /** 장바구니에 담고 결제창에서 인증까지 마칩니다. */
    private Checkout checkout(Long optionId, int quantity) {
        LoginMember buyer = member();
        cartService.add(buyer.getId(), optionId, quantity);
        return prepare(buyer, optionId, PRICE * quantity, null, 0);
    }

    private Checkout prepare(LoginMember buyer, Long optionId, long amount, Long couponId, long points) {
        Long itemId = cartService.list(buyer.getId()).getFirst().id();
        String orderUid = paymentService.prepare(buyer.getId(), request(itemId, amount, couponId, points));
        return new Checkout(buyer, optionId, orderUid, toss.authenticate(orderUid, amount), amount);
    }

    private static OrderRequest request(Long itemId, long amount, Long couponId, long points) {
        return new OrderRequest(Set.of(itemId), "테스터", "010-0000-0000", "서울시 테스트로 1", couponId, points, amount);
    }

    private PaymentState confirm(Checkout c) {
        return paymentService.confirm(c.buyer.getId(), c.orderUid, c.paymentKey, c.amount);
    }

    private PaymentState state(Checkout c) {
        return paymentService.confirm(c.buyer.getId(), c.orderUid, c.paymentKey, c.amount);
    }

    private OrderStatus orderStatus(LoginMember buyer, Long orderId) {
        return orderService.get(buyer.getId(), orderId).status();
    }

    private void settleNow() {
        jdbc.update("update payment set next_attempt_at = utc_timestamp(6) - interval 1 second where status = 'CONFIRMING'");
        paymentService.settleDue();
    }

    private void refundNow() {
        jdbc.update("update payment_refund set next_attempt_at = utc_timestamp(6) - interval 1 second where status = 'PENDING'");
        refundDispatcher.refundDue();
    }

    private RefundService.RefundResponse refund(Long orderId) {
        return refundService.listByOrder(orderId).getFirst();
    }

    /** 정가의 50%(5,000원)로 파는 타임세일. 시각은 지금부터의 초입니다. */
    private void timeSale(Long optionId, int startsIn, int endsIn) {
        jdbc.update("""
                update product set time_sale_rate = 50, time_sale_price = 5000,
                    time_sale_starts_at = utc_timestamp(6) + interval ? second,
                    time_sale_ends_at = utc_timestamp(6) + interval ? second
                where id = (select product_id from product_option where id = ?)""", startsIn, endsIn, optionId);
    }

    private Long brandId(Checkout c) {
        return jdbc.queryForObject("select p.brand_id from product p join product_option o on o.product_id = p.id where o.id = ?",
                Long.class, c.optionId);
    }

    private int stock(Checkout c) {
        return optionRepository.findById(c.optionId).orElseThrow().getStock();
    }

    private LoginMember member() {
        String email = UUID.randomUUID() + "@example.com";
        memberService.signUp(email, "test-pass-1", "테스터");
        return memberService.loadUserByUsername(email);
    }

    private Long option(int stock) {
        Brand brand = brandRepository.save(new Brand("테스트-" + UUID.randomUUID().toString().substring(0, 8)));
        Product product = Product.builder().brand(brand).name("테스트 상품").subCategory(SubCategory.TSHIRT)
                .description("테스트").listPrice(10000).discountRate(10).colorHex("#000000")
                .createdAt(Instant.now()).build();
        product.addOption("M", stock);
        return productRepository.save(product).getOptions().getFirst().getId();
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, LoginMember member, String body) {
        return request.with(csrf()).with(user(member)).contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
