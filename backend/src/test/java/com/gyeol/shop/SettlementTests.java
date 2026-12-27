package com.gyeol.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.gyeol.shop.cart.CartService;
import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.member.MemberService;
import com.gyeol.shop.order.OrderService;
import com.gyeol.shop.order.OrderStatus;
import com.gyeol.shop.order.ReturnReason;
import com.gyeol.shop.order.ReturnService;
import com.gyeol.shop.partner.PartnerService;
import com.gyeol.shop.product.AdminProductService;
import com.gyeol.shop.product.AdminProductService.NewOption;
import com.gyeol.shop.product.AdminProductService.ProductForm;
import com.gyeol.shop.product.SubCategory;
import com.gyeol.shop.settlement.SettlementService;
import com.gyeol.shop.settlement.SettlementService.Amount;
import com.gyeol.shop.settlement.SettlementService.BrandAmount;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** 배송이 끝난 시각과 반품을 처리한 시각을 과거로 옮겨서 셉니다. 브랜드는 테스트마다 새로 만듭니다. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class SettlementTests {

    private static final YearMonth MARCH = YearMonth.of(2021, 3);
    private static final YearMonth APRIL = YearMonth.of(2021, 4);
    private static final Amount NOTHING = new Amount(0, 0, 0, 0, 0);

    @Autowired MockMvc mvc;
    @Autowired MemberService memberService;
    @Autowired PartnerService partnerService;
    @Autowired AdminProductService productService;
    @Autowired CartService cartService;
    @Autowired OrderService orderService;
    @Autowired ReturnService returnService;
    @Autowired SettlementService settlementService;
    @Autowired JdbcTemplate jdbc;

    LoginMember buyer;

    record Shop(Long brandId, String brand, Long productId) {
    }

    @BeforeEach
    void signUp() {
        buyer = member();
    }

    @Test
    void 반품을_뺀_판매가에서_주문할_때의_수수료를_뺀다() {
        Shop shop = shop(10010);
        partnerService.changeCommissionRate(shop.brandId(), 19);
        jdbc.update("update member set point_balance = 5000 where id = ?", buyer.getId());
        Long first = order(3, 5000, shop);
        partnerService.changeCommissionRate(shop.brandId(), 33);
        Long second = order(1, 0, shop);
        deliver(first, "2021-03-10T03:00:00Z");
        deliver(second, "2021-03-11T03:00:00Z");
        Long returnId = request(first, shop, null);
        returnService.complete(returnId);
        processedAt(returnId, "2021-03-12T03:00:00Z");

        var march = settlementService.brand(shop.brandId(), MARCH, 0);
        // 20,020원의 19%는 3,803.8원, 10,010원의 33%는 3,303.3원이고 배송마다 원 아래를 버립니다. 쓴 적립금은 빼지 않습니다.
        assertThat(march.amount()).isEqualTo(new Amount(2, 40040, 10010, 7106, 22924));
        assertThat(march.closed()).isTrue();
        assertThat(march.commissionRate()).isEqualTo(33);
        assertThat(march.pending()).isEqualTo(NOTHING);
        assertThat(march.lines().items()).containsExactly(
                new SettlementService.Line(second, Instant.parse("2021-03-18T03:00:00Z"), 33, 10010, 0, 3303, 6707),
                new SettlementService.Line(first, Instant.parse("2021-03-17T03:00:00Z"), 19, 30030, 10010, 3803, 16217));
    }

    @Test
    void 반품_신청_기간이_끝난_한국_날짜의_달에_정산한다() {
        Shop shop = shop(10000);
        Long march = order(1, 0, shop);
        Long april = order(1, 0, shop);
        deliver(march, "2021-03-24T14:59:59Z"); // 7일 뒤가 한국 3월 31일 23:59:59
        deliver(april, "2021-03-24T15:00:00Z"); // 7일 뒤가 한국 4월 1일 00:00

        assertThat(orders(shop, MARCH)).containsExactly(march);
        assertThat(orders(shop, APRIL)).containsExactly(april);
    }

    @Test
    void 처리_중인_반품과_교환이_있으면_처리한_달에_정산한다() {
        Shop shop = shop(10000);
        Long completed = order(1, 0, shop);
        Long rejected = order(1, 0, shop);
        Long exchanged = order(1, 0, shop);
        for (Long id : List.of(completed, rejected, exchanged)) {
            deliver(id, "2021-03-10T03:00:00Z");
        }
        Long toComplete = request(completed, shop, null);
        Long toReject = request(rejected, shop, null);
        Long toExchange = request(exchanged, shop, "L");

        var before = settlementService.brand(shop.brandId(), MARCH, 0);
        assertThat(before.amount()).isEqualTo(NOTHING);
        assertThat(before.pending()).isEqualTo(new Amount(3, 30000, 0, 6000, 24000));

        returnService.complete(toComplete);
        returnService.reject(toReject, "착용 흔적");
        returnService.complete(toExchange);
        for (Long id : List.of(toComplete, toReject, toExchange)) {
            processedAt(id, "2021-04-05T03:00:00Z");
        }
        var april = settlementService.brand(shop.brandId(), APRIL, 0);
        assertThat(april.amount()).isEqualTo(new Amount(3, 30000, 10000, 4000, 16000));
        assertThat(april.pending()).isEqualTo(NOTHING);
        assertThat(april.lines().items()).extracting(SettlementService.Line::confirmedAt)
                .containsOnly(Instant.parse("2021-04-05T03:00:00Z"));
        assertThat(orders(shop, MARCH)).isEmpty();
    }

    @Test
    void 취소한_주문은_빼고_반품_신청_기간이_남은_주문은_확정하지_않는다() {
        Shop shop = shop(10000);
        orderService.cancel(buyer.getId(), order(1, 0, shop));
        order(1, 0, shop);
        Instant now = Instant.now();
        Instant justConfirmed = now.minus(Duration.ofDays(7)).minusSeconds(60);
        Long confirmed = order(2, 0, shop);
        deliver(confirmed, justConfirmed.toString());
        deliver(order(3, 0, shop), now.minus(Duration.ofDays(7)).plusSeconds(600).toString());

        YearMonth month = YearMonth.from(justConfirmed.plus(Duration.ofDays(7)).atZone(ZoneId.of("Asia/Seoul")));
        var settlement = settlementService.brand(shop.brandId(), month, 0);
        assertThat(settlement.lines().items()).extracting(SettlementService.Line::orderId).containsExactly(confirmed);
        assertThat(settlement.pending()).isEqualTo(new Amount(2, 40000, 0, 8000, 32000));
    }

    @Test
    void 섞인_주문은_브랜드마다_나눠_정산하고_관리자는_합계를_본다() {
        YearMonth month = YearMonth.of(2021, 7);
        Shop a = shop(10000);
        Shop b = shop(30000);
        partnerService.changeCommissionRate(b.brandId(), 0);
        deliver(order(1, 0, a, b), "2021-07-01T03:00:00Z");

        var report = settlementService.month(month);
        assertThat(report.brands()).containsExactlyInAnyOrder(
                new BrandAmount(a.brandId(), a.brand(), new Amount(1, 10000, 0, 2000, 8000)),
                new BrandAmount(b.brandId(), b.brand(), new Amount(1, 30000, 0, 0, 30000)));
        assertThat(report.total()).isEqualTo(new Amount(2, 40000, 0, 2000, 38000));
        assertThat(settlementService.month(YearMonth.of(2021, 6)).total()).isEqualTo(NOTHING);
    }

    @Test
    void 주문이_많으면_나눠서_보여_준다() {
        Shop shop = shop(10000);
        for (int i = 0; i < 21; i++) {
            deliver(order(1, 0, shop), "2021-03-10T03:00:00Z");
        }
        var first = settlementService.brand(shop.brandId(), MARCH, 0);
        var second = settlementService.brand(shop.brandId(), MARCH, 1);
        assertThat(first.amount().orderCount()).isEqualTo(21);
        assertThat(first.lines().totalPages()).isEqualTo(2);
        assertThat(first.lines().items()).hasSize(20).doesNotContainAnyElementsOf(second.lines().items());
        assertThat(second.lines().items()).hasSize(1);
        assertThat(second.amount()).isEqualTo(first.amount());
    }

    @Test
    void 담당자는_자기_브랜드의_정산만_보고_수수료는_관리자만_바꾼다() throws Exception {
        Shop shop = shop(10000);
        deliver(order(1, 0, shop), "2021-03-10T03:00:00Z");
        LoginMember manager = member();
        partnerService.accept(manager.getId(), partnerService.invite(shop.brandId()).code());
        LoginMember other = member();
        partnerService.accept(other.getId(), partnerService.invite(shop(10000).brandId()).code());
        String email = UUID.randomUUID() + "@example.com";
        memberService.createAdmin(email, "admin-pass-1");
        LoginMember admin = memberService.loadUserByUsername(email);
        String one = "/api/admin/settlements/" + shop.brandId() + "?month=2021-03";
        String rate = "/api/admin/brands/" + shop.brandId() + "/commission-rate";

        mvc.perform(get("/api/partner/settlements?month=2021-03").with(user(manager)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.month").value("2021-03"))
                .andExpect(jsonPath("$.amount.payout").value(8000));
        mvc.perform(get("/api/partner/settlements?month=2021-03").with(user(other)))
                .andExpect(jsonPath("$.amount.payout").value(0));
        mvc.perform(get("/api/partner/settlements?month=2021-03").with(user(buyer))).andExpect(status().isForbidden());
        mvc.perform(get(one).with(user(manager))).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/settlements?month=2021-03").with(user(manager))).andExpect(status().isForbidden());
        mvc.perform(get(one).with(user(admin))).andExpect(jsonPath("$.brand").value(shop.brand()));
        mvc.perform(get("/api/admin/settlements/0?month=2021-03").with(user(admin))).andExpect(status().isNotFound());
        for (String month : List.of("2999-01", "1999-12", "2021-13", "x")) {
            mvc.perform(get("/api/admin/settlements").param("month", month).with(user(admin)))
                    .andExpect(status().isBadRequest());
        }

        mvc.perform(changeRate(rate, "10", manager)).andExpect(status().isForbidden());
        for (String invalid : List.of("-1", "101", "null")) {
            mvc.perform(changeRate(rate, invalid, admin)).andExpect(status().isBadRequest());
        }
        mvc.perform(changeRate("/api/admin/brands/0/commission-rate", "10", admin)).andExpect(status().isNotFound());
        mvc.perform(changeRate(rate, "10", admin)).andExpect(status().isNoContent());
        assertThat(partnerService.list(shop.brand(), 0).items().getFirst().commissionRate()).isEqualTo(10);
    }

    private static MockHttpServletRequestBuilder changeRate(String url, String rate, LoginMember member) {
        return put(url).with(user(member)).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"commissionRate\":" + rate + "}");
    }

    private List<Long> orders(Shop shop, YearMonth month) {
        return settlementService.brand(shop.brandId(), month, 0).lines().items().stream()
                .map(SettlementService.Line::orderId).toList();
    }

    private Shop shop(int price) {
        String brand = "정산-" + UUID.randomUUID();
        Long productId = productService.create(
                new ProductForm(brand, "정산 상품", SubCategory.TSHIRT, "설명", price, 0, "#000000"),
                List.of(new NewOption("M", 100), new NewOption("L", 100)));
        return new Shop(productService.get(productId).product().brandId(), brand, productId);
    }

    private Long order(int quantity, long points, Shop... shops) {
        for (Shop shop : shops) {
            cartService.add(buyer.getId(), productService.get(shop.productId()).options().getFirst().id(), quantity);
        }
        Set<Long> cart = cartService.list(buyer.getId()).stream().map(c -> c.id()).collect(Collectors.toSet());
        return orderService.place(buyer.getId(), cart, "테스터", "010-0000-0000", "서울시 테스트로 1", null, points, null);
    }

    /** 배송을 끝내고, 정산이 보는 배송 완료 시각을 옮깁니다. */
    private void deliver(Long orderId, String at) {
        for (var next : List.of(OrderStatus.PREPARING, OrderStatus.SHIPPING, OrderStatus.DELIVERED)) {
            orderService.changeStatus(orderId, next);
        }
        jdbc.update("update shipment set delivered_at = ? where order_id = ?", utc(at), orderId);
    }

    /** 신청 기간이 지난 것으로 옮긴 주문도 신청할 수 있게, 신청하는 동안만 방금 배송한 것으로 바꿉니다. */
    private Long request(Long orderId, Shop shop, String exchangeSize) {
        var deliveredAt = jdbc.queryForObject("select delivered_at from shipment where order_id = ?",
                LocalDateTime.class, orderId);
        jdbc.update("update shipment set delivered_at = utc_timestamp(6) where order_id = ?", orderId);
        Long itemId = orderService.get(buyer.getId(), orderId).items().stream()
                .filter(i -> i.productId().equals(shop.productId())).findFirst().orElseThrow().id();
        Long returnId = returnService.request(buyer.getId(), orderId, itemId, 1, ReturnReason.SIZE, null, exchangeSize);
        jdbc.update("update shipment set delivered_at = ? where order_id = ?", deliveredAt, orderId);
        return returnId;
    }

    private void processedAt(Long returnId, String at) {
        jdbc.update("update order_return set processed_at = ? where id = ?", utc(at), returnId);
    }

    private static LocalDateTime utc(String instant) {
        return LocalDateTime.ofInstant(Instant.parse(instant), ZoneOffset.UTC);
    }

    private LoginMember member() {
        String email = UUID.randomUUID() + "@example.com";
        memberService.signUp(email, "test-pass-1", "테스터");
        return memberService.loadUserByUsername(email);
    }
}
