package com.gyeol.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.gyeol.shop.cart.CartService;
import com.gyeol.shop.coupon.Coupon;
import com.gyeol.shop.coupon.CouponRepository;
import com.gyeol.shop.coupon.CouponService;
import com.gyeol.shop.coupon.DiscountType;
import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.member.MemberService;
import com.gyeol.shop.order.OrderService;
import com.gyeol.shop.order.OrderStatus;
import com.gyeol.shop.order.ReturnReason;
import com.gyeol.shop.order.ReturnService;
import com.gyeol.shop.product.AdminProductService;
import com.gyeol.shop.product.AdminProductService.NewOption;
import com.gyeol.shop.product.AdminProductService.ProductForm;
import com.gyeol.shop.product.SubCategory;
import com.gyeol.shop.sales.SalesService;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

/** 다른 테스트의 주문과 섞이지 않게 테스트마다 다른 과거 날짜로 주문을 옮겨서 셉니다. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class SalesTests {

    @Autowired MockMvc mvc;
    @Autowired MemberService memberService;
    @Autowired AdminProductService productService;
    @Autowired CartService cartService;
    @Autowired OrderService orderService;
    @Autowired ReturnService returnService;
    @Autowired CouponService couponService;
    @Autowired CouponRepository couponRepository;
    @Autowired SalesService salesService;
    @Autowired EntityManager em;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate tx;

    LoginMember buyer;

    @BeforeEach
    void signUp() {
        String email = UUID.randomUUID() + "@example.com";
        memberService.signUp(email, "test-pass-1", "테스터");
        buyer = memberService.loadUserByUsername(email);
    }

    @Test
    void 취소와_완료한_반품과_쿠폰과_적립금을_뺀_매출을_계산한다() {
        LocalDate day = LocalDate.of(2020, 3, 10);
        Long product = productService.create(new ProductForm("소금창고", "매출-" + UUID.randomUUID(),
                SubCategory.TSHIRT, "설명", 10000, 0, "#000000"), List.of(new NewOption("M", 50), new NewOption("L", 50)));
        tx.executeWithoutResult(s -> em.createQuery("update Member m set m.pointBalance = 2000 where m.id = :id")
                .setParameter("id", buyer.getId()).executeUpdate());
        Coupon coupon = couponRepository.save(Coupon.builder().name("매출 쿠폰").discountType(DiscountType.FIXED)
                .discountValue(3000).totalQuantity(1).expiresAt(Instant.now().plusSeconds(3600)).build());

        // 결제 25,000원. 1개는 반품, 1개는 교환을 완료하고 1개는 반품을 신청만 합니다.
        Long returned = order(product, 3, couponService.issue(buyer.getId(), coupon.getId()), 2000,
                "2020-03-10T03:00:00Z");
        deliver(returned);
        returnService.complete(requestReturn(returned));
        Long itemId = orderService.get(buyer.getId(), returned).items().getFirst().id();
        returnService.complete(returnService.request(buyer.getId(), returned, itemId, 1, ReturnReason.SIZE, null, "L"));
        requestReturn(returned);
        Long canceled = order(product, 5, null, "2020-03-10T03:00:00Z");
        orderService.cancel(buyer.getId(), canceled);
        order(product, 1, null, "2020-03-10T03:00:00Z");

        var report = salesService.report(day, day, null);
        assertThat(report.summary()).isEqualTo(
                new SalesService.Summary(40000, 3000, 2000, 35000, 8333, 26667, 2, 1, 50000));
        // 반품률은 배송이 끝난 수량을 기준으로 합니다.
        assertThat(report.returns().delivered()).isEqualTo(3);
        assertThat(report.returns().returned()).isEqualTo(1);
        assertThat(report.topProducts()).singleElement().satisfies(p -> {
            assertThat(p.productId()).isEqualTo(product);
            assertThat(p.sold()).isEqualTo(3);
            assertThat(p.returned()).isEqualTo(1);
            assertThat(p.amount()).isEqualTo(30000);
        });
    }

    @Test
    void 한국_날짜로_나누고_주문이_없는_날도_보여_준다() {
        Long product = product(10000, 50);
        order(product, 1, null, "2020-05-01T14:59:59Z"); // 한국 5월 1일 23:59:59
        order(product, 2, null, "2020-05-01T15:00:00Z"); // 한국 5월 2일 00:00
        order(product, 4, null, "2020-05-03T15:00:00Z"); // 한국 5월 4일 00:00

        var report = salesService.report(LocalDate.of(2020, 5, 1), LocalDate.of(2020, 5, 3), null);
        assertThat(report.daily()).extracting(SalesService.DailySales::netSales).containsExactly(10000L, 20000L, 0L);
        assertThat(report.summary().netSales()).isEqualTo(30000);
    }

    @Test
    void 취소와_반품은_주문한_날에만_반영한다() {
        Long product = product(10000, 50);
        Long returned = order(product, 2, null, "2020-09-01T03:00:00Z");
        deliver(returned);
        returnService.complete(requestReturn(returned));
        orderService.cancel(buyer.getId(), order(product, 3, null, "2020-09-02T03:00:00Z"));
        order(product, 1, null, "2020-09-02T03:00:00Z");

        var daily = salesService.report(LocalDate.of(2020, 9, 1), LocalDate.of(2020, 9, 2), null).daily();
        assertThat(daily).containsExactly(new SalesService.DailySales(LocalDate.of(2020, 9, 1), 10000, 1),
                new SalesService.DailySales(LocalDate.of(2020, 9, 2), 10000, 1));
    }

    @Test
    void 저장한_합계도_배송과_취소와_반품에_맞춰_바뀐다() {
        LocalDate day = LocalDate.of(2020, 10, 1);
        Long product = product(10000, 50);
        Long kept = order(product, 3, null, "2020-10-01T03:00:00Z");
        Long canceled = order(product, 2, null, "2020-10-01T03:00:00Z");
        assertThat(salesService.report(day, day, null).summary().netSales()).isEqualTo(50000);
        assertThat(fresh(day)).isTrue();

        orderService.cancel(buyer.getId(), canceled);
        assertThat(fresh(day)).isFalse();
        var report = salesService.report(day, day, null);
        assertThat(report.summary()).isEqualTo(
                new SalesService.Summary(30000, 0, 0, 30000, 0, 30000, 1, 1, 20000));
        assertThat(report.returns().delivered()).isZero();

        deliver(kept);
        assertThat(salesService.report(day, day, null).returns().delivered()).isEqualTo(3);

        returnService.complete(requestReturn(kept));
        report = salesService.report(day, day, null);
        assertThat(report.summary().netSales()).isEqualTo(20000);
        assertThat(report.returns()).isEqualTo(new SalesService.ReturnCount(3, 1));
        assertThat(report.topProducts()).singleElement().extracting(p -> p.sold()).isEqualTo(2L);
        assertThat(fresh(day)).isTrue();
    }

    @Test
    void 저장한_날과_아직_저장하지_않는_날을_함께_더한다() {
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Seoul"));
        LocalDate past = today.minusDays(3);
        Long product = product(10000, 1000);
        var before = salesService.report(past, today, null);
        // 다른 테스트의 상품보다 많이 팔아 순위의 맨 앞에 오게 합니다.
        order(product, 90, null, past.atStartOfDay(ZoneId.of("Asia/Seoul")).toInstant().toString());
        order(product, 90, null, Instant.now().toString());

        var after = salesService.report(past, today, null);
        assertThat(after.summary().netSales() - before.summary().netSales()).isEqualTo(1800000);
        assertThat(after.daily().getFirst().netSales() - before.daily().getFirst().netSales()).isEqualTo(900000);
        assertThat(after.topProducts()).filteredOn(p -> p.productId().equals(product)).singleElement()
                .extracting(p -> p.sold()).isEqualTo(180L);
        assertThat(fresh(past)).isTrue();
        assertThat(fresh(today.minusDays(1))).isFalse();
    }

    @Test
    void 팔린_수량이_같으면_금액이_큰_상품이_앞선다() {
        LocalDate day = LocalDate.of(2020, 8, 1);
        Long expensive = product(90000, 50);
        Long older = product(10000, 50);
        Long newer = product(10000, 50);
        for (Long id : List.of(older, newer, expensive)) {
            order(id, 1, null, "2020-08-01T03:00:00Z");
        }

        assertThat(salesService.report(day, day, null).topProducts())
                .extracting(SalesService.ProductSales::productId).containsExactly(expensive, newer, older);
    }

    @Test
    void 많이_팔린_순서로_보여_주고_모두_반품한_상품은_뺀다() {
        LocalDate day = LocalDate.of(2020, 7, 1);
        Long few = product(90000, 50);
        Long many = product(10000, 50);
        Long allReturned = product(10000, 50);
        order(few, 1, null, "2020-07-01T03:00:00Z");
        order(many, 4, null, "2020-07-01T03:00:00Z");
        Long orderId = order(allReturned, 1, null, "2020-07-01T03:00:00Z");
        deliver(orderId);
        returnService.complete(requestReturn(orderId));

        assertThat(salesService.report(day, day, null).topProducts())
                .extracting(p -> p.productId()).containsExactly(many, few);
    }

    @Test
    void 판매_중인_상품의_품절_임박과_품절을_나눈다() {
        var before = salesService.stock(null);
        product(10000, 5);
        product(10000, 6);
        product(10000, 0);
        productService.changeOnSale(product(10000, 1), false);

        var after = salesService.stock(null);
        assertThat(after.low().total()).isEqualTo(before.low().total() + 1);
        assertThat(after.soldOut().total()).isEqualTo(before.soldOut().total() + 1);
        assertThat(after.low().options()).allMatch(o -> o.stock() >= 1 && o.stock() <= 5);
    }

    @Test
    void 관리자만_올바른_기간으로_볼_수_있다() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        memberService.createAdmin(email, "test-pass-1");
        LoginMember admin = memberService.loadUserByUsername(email);

        mvc.perform(get("/api/admin/sales?from=2020-01-01&to=2020-01-01")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/sales?from=2020-01-01&to=2020-01-01").with(user(buyer)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/sales/stock").with(user(buyer))).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/sales?from=2020-01-01&to=2020-12-31").with(user(admin)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.daily.length()").value(366))
                .andExpect(jsonPath("$.daily[0].date").value("2020-01-01"));
        mvc.perform(get("/api/admin/sales?from=2020-01-01&to=2021-01-01").with(user(admin)))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/sales?from=2020-01-02&to=2020-01-01").with(user(admin)))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/sales?from=x&to=2020-01-01").with(user(admin))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/admin/sales/stock").with(user(admin))).andExpect(status().isOk())
                .andExpect(jsonPath("$.lowStockLimit").value(5));
    }

    private Long order(Long productId, int quantity, Long memberCouponId, String orderedAt) {
        return order(productId, quantity, memberCouponId, 0, orderedAt);
    }

    private Long order(Long productId, int quantity, Long memberCouponId, long usedPoints, String orderedAt) {
        cartService.add(buyer.getId(), productService.get(productId).options().getFirst().id(), quantity);
        Long id = orderService.place(buyer.getId(), Set.of(cartService.list(buyer.getId()).getFirst().id()),
                "테스터", "010-0000-0000", "서울시 테스트로 1", memberCouponId, usedPoints, null);
        // 앱이 저장하는 방식 그대로 시각을 바꾸려고 JDBC 대신 JPA로 고칩니다.
        tx.executeWithoutResult(s -> em.createQuery("update Order o set o.orderedAt = :at where o.id = :id")
                .setParameter("at", Instant.parse(orderedAt)).setParameter("id", id).executeUpdate());
        // 앱은 지난 날에 주문을 넣지 않으므로, 이미 저장한 합계가 있으면 직접 낡았다고 표시합니다.
        jdbc.update("update sales_day set stale = true");
        return id;
    }

    private boolean fresh(LocalDate day) {
        return jdbc.queryForObject("select count(*) from sales_day where day = ? and stale = false", Integer.class, day) == 1;
    }

    private void deliver(Long orderId) {
        for (var next : List.of(OrderStatus.PREPARING, OrderStatus.SHIPPING, OrderStatus.DELIVERED)) {
            orderService.changeStatus(orderId, next);
        }
    }

    private Long requestReturn(Long orderId) {
        Long itemId = orderService.get(buyer.getId(), orderId).items().getFirst().id();
        return returnService.request(buyer.getId(), orderId, itemId, 1, ReturnReason.SIZE, null, null);
    }

    private Long product(int price, int stock) {
        return productService.create(new ProductForm("소금창고", "매출-" + UUID.randomUUID(), SubCategory.TSHIRT, "설명",
                price, 0, "#000000"), List.of(new NewOption("M", stock)));
    }
}
