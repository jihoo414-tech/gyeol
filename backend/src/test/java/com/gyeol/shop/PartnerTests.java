package com.gyeol.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.gyeol.shop.cart.CartService;
import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.member.MemberService;
import com.gyeol.shop.order.OrderService;
import com.gyeol.shop.order.OrderService.OrderLine;
import com.gyeol.shop.order.OrderService.OrderResponse;
import com.gyeol.shop.order.OrderStatus;
import com.gyeol.shop.order.ReturnReason;
import com.gyeol.shop.order.ReturnService;
import com.gyeol.shop.partner.PartnerService;
import com.gyeol.shop.product.AdminProductService;
import com.gyeol.shop.product.AdminProductService.NewOption;
import com.gyeol.shop.product.AdminProductService.ProductForm;
import com.gyeol.shop.product.ProductApproval;
import com.gyeol.shop.product.SubCategory;
import com.gyeol.shop.question.QuestionService;
import com.gyeol.shop.sales.SalesService;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;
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
class PartnerTests {

    @Autowired MockMvc mvc;
    @Autowired MemberService memberService;
    @Autowired PartnerService partnerService;
    @Autowired AdminProductService productService;
    @Autowired CartService cartService;
    @Autowired OrderService orderService;
    @Autowired ReturnService returnService;
    @Autowired SalesService salesService;
    @Autowired QuestionService questionService;
    @Autowired JdbcTemplate jdbc;

    /** 담당자가 있는 브랜드와 그 브랜드의 상품 하나 */
    record Shop(Long brandId, String brand, LoginMember manager, Long productId) {
    }

    @Test
    void 초대_링크로_담당자가_되고_해제하면_바로_막힌다() throws Exception {
        LoginMember admin = admin();
        LoginMember partner = member();
        String name = brandName();
        mvc.perform(json(post("/api/admin/brands"), partner, "{\"name\":\"" + name + "\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(json(post("/api/admin/brands"), admin, "{\"name\":\" " + name + " \"}"))
                .andExpect(status().isCreated());
        mvc.perform(json(post("/api/admin/brands"), admin, "{\"name\":\"" + name + "\"}"))
                .andExpect(status().isConflict());
        Long brandId = partnerService.list(name, 0).items().getFirst().id();
        String old = partnerService.invite(brandId).code();
        String code = partnerService.invite(brandId).code();
        // 코드는 해시로만 저장합니다.
        assertThat(jdbc.queryForObject("select code_hash from brand_invite where brand_id = ?", String.class, brandId))
                .hasSize(64).isNotEqualTo(code);

        mvc.perform(get("/api/partner/invites/" + code)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/partner/invites/" + old).with(user(partner))).andExpect(status().isNotFound());
        mvc.perform(get("/api/partner/invites/" + code).with(user(partner)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value(name));
        mvc.perform(get("/api/partner/products").with(user(partner))).andExpect(status().isForbidden());
        mvc.perform(json(post("/api/partner/invites/" + code + "/accept"), partner, "{}")).andExpect(status().isOk());
        mvc.perform(json(post("/api/partner/invites/" + code + "/accept"), member(), "{}"))
                .andExpect(status().isNotFound());

        mvc.perform(get("/api/auth/me").with(user(partner))).andExpect(jsonPath("$.brand.name").value(name));
        mvc.perform(get("/api/partner/products").with(user(partner))).andExpect(status().isOk());
        mvc.perform(get("/api/admin/products").with(user(partner))).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/brands").param("q", name).with(user(admin)))
                .andExpect(jsonPath("$.items[0].managers[0].email").value(partner.getUsername()))
                .andExpect(jsonPath("$.items[0].inviteExpiresAt").isEmpty());

        mvc.perform(json(delete("/api/admin/brands/" + brandId + "/managers/" + partner.getId()), admin, ""))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/partner/products").with(user(partner))).andExpect(status().isForbidden());
        mvc.perform(get("/api/auth/me").with(user(partner))).andExpect(jsonPath("$.brand").isEmpty());
        assertThat(partnerService.list("없는 브랜드 " + UUID.randomUUID(), 0).items()).isEmpty();
    }

    @Test
    void 기한이_지난_초대와_두_번째_브랜드는_받지_않는다() {
        Shop shop = shop();
        Long other = partnerService.addBrand(brandName());
        String expired = partnerService.invite(other).code();
        jdbc.update("update brand_invite set expires_at = utc_timestamp(6) - interval 1 second where brand_id = ?", other);
        assertThatThrownBy(() -> partnerService.accept(member().getId(), expired))
                .isInstanceOf(ApiException.class).hasMessageContaining("초대 링크");

        String code = partnerService.invite(other).code();
        assertThatThrownBy(() -> partnerService.accept(shop.manager().getId(), code))
                .isInstanceOf(ApiException.class).hasMessageContaining("한 브랜드만");
        // 거절된 초대는 다른 회원이 쓸 수 있게 남아 있습니다.
        assertThat(partnerService.accept(member().getId(), code).id()).isEqualTo(other);
    }

    @Test
    void 한_초대를_두_명이_동시에_받으면_한_명만_담당자가_된다() throws Exception {
        Long brandId = partnerService.addBrand(brandName());
        try (var pool = Executors.newFixedThreadPool(2)) {
            for (int i = 0; i < 5; i++) {
                String code = partnerService.invite(brandId).code();
                Long a = member().getId();
                Long b = member().getId();
                var start = new CyclicBarrier(2);
                var first = pool.submit(() -> succeeds(start, () -> partnerService.accept(a, code)));
                var second = pool.submit(() -> succeeds(start, () -> partnerService.accept(b, code)));
                assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(true, false);
            }
        }
    }

    @Test
    void 담당자는_자기_브랜드의_상품만_등록하고_고친다() throws Exception {
        Shop shop = shop();
        Shop other = shop();
        // 다른 브랜드 이름을 보내도 자기 브랜드로 등록됩니다.
        String created = mvc.perform(json(post("/api/partner/products"), shop.manager(),
                        "{\"product\":" + info(other.brand()) + ",\"options\":[{\"size\":\"M\",\"stock\":3}]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Long id = Long.valueOf(created.replaceAll("\\D", ""));
        assertThat(productService.get(id).product().brandId()).isEqualTo(shop.brandId());
        mvc.perform(json(put("/api/partner/products/" + id), shop.manager(), info(other.brand())))
                .andExpect(status().isNoContent());
        assertThat(productService.get(id).product().brandId()).isEqualTo(shop.brandId());
        // 관리자는 브랜드를 꼭 적어야 합니다.
        mvc.perform(json(put("/api/admin/products/" + id), admin(), info(""))).andExpect(status().isBadRequest());

        Long optionId = productService.get(id).options().getFirst().id();
        mvc.perform(json(post("/api/partner/options/" + optionId + "/stock"), shop.manager(), "{\"change\":2}"))
                .andExpect(jsonPath("$.stock").value(5));
        mvc.perform(get("/api/partner/products").with(user(shop.manager())))
                .andExpect(jsonPath("$.totalItems").value(2))
                .andExpect(jsonPath("$.items[0].product.id").value(id));
    }

    /** 새 주소를 추가하면 여기에도 넣어서 브랜드 확인을 빠뜨리지 않게 합니다. */
    @Test
    void 다른_브랜드의_것은_없는_것으로_보인다() throws Exception {
        Shop shop = shop();
        Shop other = shop();
        LoginMember buyer = member();
        Long orderId = order(buyer, other);
        shipAll(orderId);
        Long returnId = requestReturn(buyer, orderId, other);
        Long shipmentId = orderService.listShipments(other.brandId(), null, 0).items().getFirst().id();
        Long questionId = questionService.ask(buyer.getId(), other.productId(), "문의", true);
        Long optionId = productService.get(other.productId()).options().getFirst().id();
        String product = "/api/partner/products/" + other.productId();
        String release = "{\"opensAt\":\"2099-01-01T00:00:00Z\",\"limitPerMember\":1}";

        var requests = List.of(
                get(product),
                put(product).content(info(shop.brand())),
                put(product + "/on-sale").content("{\"onSale\":false}"),
                post(product + "/request-approval"),
                put(product + "/release").content(release),
                delete(product + "/release"),
                post(product + "/options").content("{\"size\":\"XL\",\"stock\":1}"),
                put(product + "/images/a/main"),
                delete(product + "/images/a"),
                post("/api/partner/options/" + optionId + "/stock").content("{\"change\":1}"),
                put("/api/partner/shipments/" + shipmentId + "/status").content("{\"status\":\"PREPARING\"}"),
                post("/api/partner/returns/" + returnId + "/complete"),
                post("/api/partner/returns/" + returnId + "/reject").content("{\"reason\":\"거절\"}"),
                put("/api/partner/questions/" + questionId + "/answer").content("{\"answer\":\"답변\"}"));
        for (var request : requests) {
            mvc.perform(request.contentType(MediaType.APPLICATION_JSON).with(user(shop.manager())).with(csrf()))
                    .andExpect(status().isNotFound());
        }
        mvc.perform(multipart(product + "/images").file("file", new byte[]{1}).with(user(shop.manager())).with(csrf()))
                .andExpect(status().isNotFound());
        assertThat(productService.get(other.productId()).onSale()).isTrue();

        for (String list : List.of("shipments", "returns", "questions")) {
            mvc.perform(get("/api/partner/" + list).with(user(shop.manager())))
                    .andExpect(jsonPath("$.totalItems").value(0));
            mvc.perform(get("/api/partner/" + list).with(user(other.manager())))
                    .andExpect(jsonPath("$.totalItems").value(1));
            mvc.perform(get("/api/partner/" + list).with(user(buyer))).andExpect(status().isForbidden());
        }
    }

    @Test
    void 담당자는_자기_상품의_비밀글까지_보고_답한다() throws Exception {
        Shop shop = shop();
        Shop other = shop();
        LoginMember asker = member();
        Long id = questionService.ask(asker.getId(), shop.productId(), "제 키에 맞을까요?", true);
        String answer = "/api/partner/questions/" + id + "/answer";
        String onProduct = "/api/products/" + shop.productId() + "/questions";

        mvc.perform(get("/api/partner/questions").param("answered", "false").with(user(shop.manager())))
                .andExpect(jsonPath("$.items[0].question.content").value("제 키에 맞을까요?"));
        mvc.perform(json(put(answer), asker, "{\"answer\":\"답변\"}")).andExpect(status().isForbidden());
        mvc.perform(json(put(answer), shop.manager(), "{\"answer\":\" \"}")).andExpect(status().isBadRequest());
        mvc.perform(json(put(answer), shop.manager(), "{\"answer\":\"M을 권합니다.\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/partner/questions").param("answered", "false").with(user(shop.manager())))
                .andExpect(jsonPath("$.totalItems").value(0));

        // 상품 상세에서도 담당자와 쓴 사람은 비밀글을 읽고, 다른 브랜드 담당자는 읽지 못합니다.
        for (LoginMember reader : List.of(shop.manager(), asker)) {
            mvc.perform(get(onProduct).with(user(reader)))
                    .andExpect(jsonPath("$.items[0].answer").value("M을 권합니다."));
        }
        mvc.perform(get(onProduct).with(user(other.manager())))
                .andExpect(jsonPath("$.items[0].content").isEmpty())
                .andExpect(jsonPath("$.items[0].answer").isEmpty());

        partnerService.removeManager(shop.brandId(), shop.manager().getId());
        mvc.perform(json(put(answer), shop.manager(), "{\"answer\":\"고침\"}")).andExpect(status().isForbidden());
        mvc.perform(get(onProduct).with(user(shop.manager()))).andExpect(jsonPath("$.items[0].content").isEmpty());
    }

    @Test
    void 담당자가_등록한_상품은_관리자가_승인해야_판다() throws Exception {
        Shop shop = shop();
        LoginMember admin = admin();
        String created = mvc.perform(json(post("/api/partner/products"), shop.manager(),
                        "{\"product\":" + info(shop.brand()) + ",\"options\":[{\"size\":\"M\",\"stock\":3}]}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        Long id = Long.valueOf(created.replaceAll("\\D", ""));
        String mine = "/api/partner/products/" + id;
        String url = "/api/admin/products/" + id;

        mvc.perform(get("/api/products/" + id)).andExpect(status().isNotFound());
        for (var request : List.of(json(put(mine + "/on-sale"), shop.manager(), "{\"onSale\":true}"),
                json(put(url + "/on-sale"), admin, "{\"onSale\":true}"))) {
            mvc.perform(request).andExpect(status().isConflict());
        }
        mvc.perform(json(post(url + "/approve"), shop.manager(), "")).andExpect(status().isForbidden());
        mvc.perform(json(post(mine + "/request-approval"), shop.manager(), "")).andExpect(status().isConflict());
        mvc.perform(get("/api/admin/products").param("approval", "PENDING").with(user(admin)))
                .andExpect(jsonPath("$.items[0].product.id").value(id));

        mvc.perform(json(post(url + "/reject"), admin, "{\"reason\":\" \"}")).andExpect(status().isBadRequest());
        mvc.perform(json(post(url + "/reject"), admin, "{\"reason\":\"설명 부족\"}")).andExpect(status().isNoContent());
        mvc.perform(json(post(url + "/approve"), admin, "")).andExpect(status().isConflict());
        mvc.perform(get(mine).with(user(shop.manager()))).andExpect(jsonPath("$.approval").value("REJECTED"))
                .andExpect(jsonPath("$.rejectReason").value("설명 부족"));

        mvc.perform(json(post(mine + "/request-approval"), shop.manager(), "")).andExpect(status().isNoContent());
        assertThat(productService.get(id).rejectReason()).isNull();
        // 승인을 기다리는 사이 다른 상품이 나와도, 승인하면 신상품 맨 앞에 옵니다.
        shop();
        mvc.perform(json(post(url + "/approve"), admin, "")).andExpect(status().isNoContent());
        mvc.perform(get("/api/products/" + id)).andExpect(status().isOk());
        mvc.perform(get("/api/products").param("sort", "NEWEST")).andExpect(jsonPath("$.items[0].id").value(id));
        // 한 번 승인받으면 담당자가 판매를 멈추고 다시 시작할 수 있습니다.
        for (String onSale : List.of("false", "true")) {
            mvc.perform(json(put(mine + "/on-sale"), shop.manager(), "{\"onSale\":" + onSale + "}"))
                    .andExpect(status().isNoContent());
        }
        // 관리자가 등록한 상품은 승인을 기다리지 않습니다.
        assertThat(productService.get(shop.productId()).approval()).isEqualTo(ProductApproval.APPROVED);
    }

    @Test
    void 승인과_거절이_겹치면_하나만_된다() throws Exception {
        try (var pool = Executors.newFixedThreadPool(2)) {
            for (int i = 0; i < 5; i++) {
                Long id = productService.createForApproval(form(brandName()), List.of(new NewOption("M", 1)), null);
                var start = new CyclicBarrier(2);
                var approve = pool.submit(() -> succeeds(start, () -> {
                    productService.approve(id);
                    return null;
                }));
                var reject = pool.submit(() -> succeeds(start, () -> {
                    productService.rejectApproval(id, "거절");
                    return null;
                }));
                assertThat(approve.get()).isNotEqualTo(reject.get());
                var product = productService.get(id);
                assertThat(product.onSale()).isEqualTo(approve.get());
                assertThat(product.approval())
                        .isEqualTo(approve.get() ? ProductApproval.APPROVED : ProductApproval.REJECTED);
            }
        }
    }

    @Test
    void 한_브랜드의_주문은_담당자가_배송한다() throws Exception {
        Shop shop = shop();
        LoginMember buyer = member();
        Long orderId = order(buyer, shop);
        mvc.perform(get("/api/partner/shipments").with(user(shop.manager())))
                .andExpect(jsonPath("$.items[0].platformShipping").value(false))
                .andExpect(jsonPath("$.items[0].receiverName").value("김하나"));
        for (String next : List.of("PREPARING", "SHIPPING", "DELIVERED")) {
            mvc.perform(ship(shop, next)).andExpect(status().isNoContent());
        }
        assertThat(order(buyer, orderId).status()).isEqualTo(OrderStatus.DELIVERED);
        assertThat(points(buyer)).isEqualTo(200);
    }

    @Test
    void 여러_브랜드가_섞인_주문은_관리자만_한_번에_배송한다() throws Exception {
        Shop a = shop();
        Shop b = shop();
        LoginMember admin = admin();
        LoginMember buyer = member();
        Long orderId = order(buyer, a, b);
        assertThat(order(buyer, orderId).platformShipping()).isTrue();

        // 담당자에게는 자기 상품과 금액만 보이고, 배송하지 않으므로 받는 분의 정보는 보이지 않습니다.
        mvc.perform(get("/api/partner/shipments").with(user(a.manager())))
                .andExpect(jsonPath("$.items[0].orderId").value(orderId))
                .andExpect(jsonPath("$.items[0].platformShipping").value(true))
                .andExpect(jsonPath("$.items[0].items.length()").value(1))
                .andExpect(jsonPath("$.items[0].productAmount").value(20000))
                .andExpect(jsonPath("$.items[0].receiverName").isEmpty())
                .andExpect(jsonPath("$.items[0].phone").isEmpty())
                .andExpect(jsonPath("$.items[0].address").isEmpty());
        mvc.perform(ship(a, "PREPARING")).andExpect(status().isConflict());

        for (String next : List.of("PREPARING", "SHIPPING", "DELIVERED")) {
            mvc.perform(json(put("/api/admin/orders/" + orderId + "/status"), admin, "{\"status\":\"" + next + "\"}"))
                    .andExpect(status().isNoContent());
            for (Shop shop : List.of(a, b)) {
                assertThat(orderService.listShipments(shop.brandId(), null, 0).items().getFirst().status())
                        .isEqualTo(OrderStatus.valueOf(next));
            }
        }
        assertThat(points(buyer)).isEqualTo(400);
        for (Shop shop : List.of(a, b)) {
            assertThat(line(buyer, orderId, shop).returnableQuantity()).isEqualTo(2);
        }
        // 반품은 상품의 브랜드가 처리합니다.
        Long returnId = requestReturn(buyer, orderId, a);
        mvc.perform(json(post("/api/partner/returns/" + returnId + "/complete"), a.manager(), "{}"))
                .andExpect(status().isNoContent());
        assertThat(points(buyer)).isEqualTo(300);
    }

    /** 규칙을 바꾸기 전에는 브랜드마다 따로 배송했습니다. */
    @Test
    void 따로_배송하던_주문은_늦은_묶음이_따라잡고_적립을_한_번만_한다() {
        Shop a = shop();
        Shop b = shop();
        LoginMember buyer = member();
        Long orderId = order(buyer, a, b);
        jdbc.update("update shipment set status = 'DELIVERED', delivered_at = utc_timestamp(6) where order_id = ? and brand_id = ?",
                orderId, a.brandId());
        assertThat(order(buyer, orderId).cancelable()).isFalse();
        returnService.complete(requestReturn(buyer, orderId, a));
        assertThat(points(buyer)).isZero();

        shipAll(orderId);
        assertThat(line(buyer, orderId, b).returnableQuantity()).isEqualTo(2);
        // 결제 40,000원의 1%에서 먼저 반품한 10,000원의 몫을 뺍니다.
        assertThat(points(buyer)).isEqualTo(300);
    }

    @Test
    void 취소하면_모든_브랜드의_주문이_취소된다() throws Exception {
        Shop a = shop();
        Shop b = shop();
        LoginMember buyer = member();
        orderService.cancel(buyer.getId(), order(buyer, a, b));
        for (Shop shop : List.of(a, b)) {
            assertThat(orderService.listShipments(shop.brandId(), null, 0).items().getFirst().status())
                    .isEqualTo(OrderStatus.CANCELED);
        }
        Long orderId = order(buyer, a);
        mvc.perform(ship(a, "PREPARING")).andExpect(status().isNoContent());
        orderService.cancel(buyer.getId(), orderId);
        mvc.perform(ship(a, "SHIPPING")).andExpect(status().isConflict());
    }

    @Test
    void 상품의_브랜드를_바꿔도_지난_주문은_팔았던_브랜드의_것이다() {
        Shop a = shop();
        Shop b = shop();
        LoginMember buyer = member();
        order(buyer, a);
        productService.edit(a.productId(), form(b.brand()));
        Long later = order(buyer, a);

        assertThat(orderService.listShipments(a.brandId(), null, 0).totalItems()).isEqualTo(1);
        assertThat(orderService.listShipments(b.brandId(), null, 0).items()).singleElement()
                .satisfies(s -> assertThat(s.orderId()).isEqualTo(later));
    }

    @Test
    void 브랜드_매출은_자기_상품만_할인을_나누기_전_금액으로_센다() throws Exception {
        LocalDate day = LocalDate.of(2020, 11, 5);
        Shop a = shop();
        Shop b = shop();
        LoginMember buyer = member();
        jdbc.update("update member set point_balance = 5000 where id = ?", buyer.getId());
        Long orderId = order(buyer, 5000, a, b);
        shipAll(orderId);
        returnService.complete(requestReturn(buyer, orderId, a));
        Long canceled = order(buyer, a);
        orderService.cancel(buyer.getId(), canceled);
        jdbc.update("update orders set ordered_at = '2020-11-05 03:00:00' where id in (?, ?)", orderId, canceled);
        jdbc.update("update sales_day set stale = true");

        var report = salesService.report(day, day, a.brandId());
        // 상품 20,000원에서 반품한 10,000원을 뺍니다. 고객이 쓴 적립금 5,000원은 빼지 않습니다.
        assertThat(report.summary())
                .isEqualTo(new SalesService.Summary(20000, 0, 0, 20000, 10000, 10000, 1, 1, 20000));
        assertThat(report.returns()).isEqualTo(new SalesService.ReturnCount(2, 1));
        assertThat(report.topProducts()).extracting(SalesService.ProductSales::productId).containsExactly(a.productId());
        assertThat(salesService.report(day, day, null).summary().productAmount()).isEqualTo(40000);

        Long optionId = productService.get(a.productId()).options().getFirst().id();
        productService.adjustStock(optionId, 3 - productService.get(a.productId()).options().getFirst().stock());
        mvc.perform(get("/api/partner/sales/stock").with(user(a.manager())))
                .andExpect(jsonPath("$.low.total").value(1))
                .andExpect(jsonPath("$.low.options[0].productId").value(a.productId()));
        mvc.perform(get("/api/partner/sales/stock").with(user(b.manager()))).andExpect(jsonPath("$.low.total").value(0));
        mvc.perform(get("/api/partner/sales").param("from", "2020-11-05").param("to", "2020-11-05")
                .with(user(b.manager()))).andExpect(jsonPath("$.summary.netSales").value(20000));
        mvc.perform(get("/api/partner/sales/stock").with(user(buyer))).andExpect(status().isForbidden());
    }

    private Shop shop() {
        String name = brandName();
        Long productId = productService.create(form(name), List.of(new NewOption("M", 1000)));
        Long brandId = productService.get(productId).product().brandId();
        LoginMember manager = member();
        partnerService.accept(manager.getId(), partnerService.invite(brandId).code());
        return new Shop(brandId, name, manager, productId);
    }

    private static String brandName() {
        return "입점-" + UUID.randomUUID();
    }

    private static ProductForm form(String brand) {
        return new ProductForm(brand, "입점 상품", SubCategory.TSHIRT, "설명", 10000, 0, "#000000");
    }

    private static String info(String brand) {
        return """
                {"brand":"%s","name":"고친 상품","subCategory":"TSHIRT","description":"설명","listPrice":10000,
                 "discountRate":0,"colorHex":"#000000"}""".formatted(brand);
    }

    /** 브랜드마다 상품을 2개씩 주문합니다. */
    private Long order(LoginMember buyer, Shop... shops) {
        return order(buyer, 0, shops);
    }

    private Long order(LoginMember buyer, long points, Shop... shops) {
        for (Shop shop : shops) {
            cartService.add(buyer.getId(), productService.get(shop.productId()).options().getFirst().id(), 2);
        }
        Set<Long> cart = cartService.list(buyer.getId()).stream().map(c -> c.id()).collect(Collectors.toSet());
        return orderService.place(buyer.getId(), cart, "김하나", "010-1234-5678", "서울시 테스트로 1", null, points, null);
    }

    private OrderResponse order(LoginMember buyer, Long orderId) {
        return orderService.get(buyer.getId(), orderId);
    }

    private OrderLine line(LoginMember buyer, Long orderId, Shop shop) {
        return order(buyer, orderId).items().stream().filter(i -> i.productId().equals(shop.productId())).findFirst()
                .orElseThrow();
    }

    /** 이 브랜드의 가장 최근 주문을 담당자가 다음 단계로 넘기는 요청 */
    private MockHttpServletRequestBuilder ship(Shop shop, String next) {
        Long id = orderService.listShipments(shop.brandId(), null, 0).items().getFirst().id();
        return json(put("/api/partner/shipments/" + id + "/status"), shop.manager(), "{\"status\":\"" + next + "\"}");
    }

    private void shipAll(Long orderId) {
        for (OrderStatus next : List.of(OrderStatus.PREPARING, OrderStatus.SHIPPING, OrderStatus.DELIVERED)) {
            orderService.changeStatus(orderId, next);
        }
    }

    private Long requestReturn(LoginMember buyer, Long orderId, Shop shop) {
        return returnService.request(buyer.getId(), orderId, line(buyer, orderId, shop).id(), 1,
                ReturnReason.CHANGE_OF_MIND, null, null);
    }

    private long points(LoginMember member) {
        return jdbc.queryForObject("select point_balance from member where id = ?", Long.class, member.getId());
    }

    private static boolean succeeds(CyclicBarrier start, Callable<?> action) throws Exception {
        start.await();
        try {
            action.call();
            return true;
        } catch (ApiException e) {
            return false;
        }
    }

    private LoginMember member() {
        String email = UUID.randomUUID() + "@example.com";
        memberService.signUp(email, "test-pass-1", "테스터");
        return memberService.loadUserByUsername(email);
    }

    private LoginMember admin() {
        String email = UUID.randomUUID() + "@example.com";
        memberService.createAdmin(email, "admin-pass-1");
        return memberService.loadUserByUsername(email);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, LoginMember member,
                                                      String body) {
        return request.with(user(member)).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body);
    }
}
