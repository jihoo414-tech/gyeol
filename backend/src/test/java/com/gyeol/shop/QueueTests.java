package com.gyeol.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.gyeol.shop.cart.CartService;
import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.member.MemberService;
import com.gyeol.shop.product.AdminProductService;
import com.gyeol.shop.product.AdminProductService.NewOption;
import com.gyeol.shop.product.AdminProductService.ProductForm;
import com.gyeol.shop.product.LimitedRelease;
import com.gyeol.shop.product.SubCategory;
import com.gyeol.shop.queue.QueueService;
import com.gyeol.shop.queue.QueueService.QueueResponse;
import com.gyeol.shop.queue.QueueService.Status;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "app.queue.capacity=2")
@AutoConfigureMockMvc
class QueueTests {

    private static final LimitedRelease OPENED = new LimitedRelease(Instant.now().minus(Duration.ofHours(1)), 2);

    @Autowired MockMvc mvc;
    @Autowired MemberService memberService;
    @Autowired AdminProductService productService;
    @Autowired CartService cartService;
    @Autowired QueueService queueService;
    @Autowired StringRedisTemplate redis;

    @Test
    void 정원이_차면_온_순서대로_기다리고_자리가_나면_앞사람부터_들어간다() {
        Long id = product(OPENED, 9);
        LoginMember first = member();
        assertThat(join(first, id).status()).isEqualTo(Status.ADMITTED);
        assertThat(join(member(), id).status()).isEqualTo(Status.ADMITTED);
        LoginMember third = member();
        QueueResponse thirdPlace = join(third, id);
        QueueResponse fourthPlace = join(member(), id);
        assertThat(thirdPlace.status()).isEqualTo(Status.WAITING);
        assertThat(thirdPlace.ahead()).isZero();
        assertThat(fourthPlace.ahead()).isEqualTo(1);
        // 다시 눌러도 뒤로 밀리지 않습니다.
        assertThat(join(third, id).ahead()).isZero();

        queueService.leave(first.getId(), List.of(id));
        assertThat(check(id, fourthPlace).status()).isEqualTo(Status.WAITING);
        assertThat(check(id, thirdPlace).status()).isEqualTo(Status.ADMITTED);
        assertThat(check(id, fourthPlace).ahead()).isZero();
    }

    @Test
    void 동시에_줄을_서도_정원만큼만_들어간다() throws Exception {
        Long id = product(OPENED, 9);
        var start = new CyclicBarrier(30);
        try (var pool = Executors.newFixedThreadPool(30)) {
            var places = IntStream.range(0, 30).mapToObj(i -> pool.submit(() -> {
                start.await();
                // 회원 번호는 확인하지 않으므로 가입하지 않고 번호만 씁니다.
                return queueService.join(1_000_000L + i, id);
            })).toList();
            int admitted = 0;
            var ahead = new TreeSet<Long>();
            for (var place : places) {
                if (place.get().status() == Status.ADMITTED) admitted++;
                else ahead.add(place.get().ahead());
            }
            assertThat(admitted).isEqualTo(2);
            assertThat(ahead).hasSize(28);
        }
    }

    @Test
    void 구매_시간이_지나면_자리가_나고_다시_줄을_서야_한다() throws Exception {
        Long id = product(OPENED, 9);
        LoginMember first = member();
        join(first, id);
        join(member(), id);
        QueueResponse next = join(member(), id);
        addToCart(first, id).andExpect(status().isCreated());

        redis.opsForZSet().add(key(id, "active"), first.getId().toString(), 1);
        addToCart(first, id).andExpect(status().isConflict());
        assertThat(check(id, next).status()).isEqualTo(Status.ADMITTED);
        assertThat(join(first, id).status()).isEqualTo(Status.WAITING);
    }

    @Test
    void 순서를_확인하지_않는_회원은_줄에서_빠진다() throws Exception {
        Long id = product(OPENED, 9);
        join(member(), id);
        join(member(), id);
        LoginMember gone = member();
        QueueResponse gonePlace = join(gone, id);
        QueueResponse next = join(member(), id);
        assertThat(next.ahead()).isEqualTo(1);

        redis.opsForZSet().add(key(id, "seen"), gone.getId().toString(), 1);
        assertThat(check(id, next).ahead()).isZero();
        mvc.perform(get("/api/queue/" + id + "/tickets/" + gonePlace.ticket())).andExpect(status().isNotFound());
        assertThat(join(gone, id).ahead()).isEqualTo(1);
    }

    @Test
    void 입장해야_담고_주문할_수_있고_주문하면_자리를_비운다() throws Exception {
        Long id = product(OPENED, 9);
        LoginMember buyer = member();
        addToCart(buyer, id).andExpect(status().isConflict());
        join(buyer, id);
        addToCart(buyer, id).andExpect(status().isCreated());

        queueService.leave(buyer.getId(), List.of(id));
        order(buyer).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("순서")));
        join(buyer, id);
        order(buyer).andExpect(status().isCreated());
        assertThat(redis.opsForZSet().zCard(key(id, "active"))).isZero();
    }

    @Test
    void 일반_상품은_줄을_서지_않는다() throws Exception {
        Long id = product(null, 9);
        LoginMember buyer = member();
        assertThat(join(buyer, id)).extracting(QueueResponse::status, QueueResponse::ticket)
                .containsExactly(Status.ADMITTED, null);
        addToCart(buyer, id).andExpect(status().isCreated());
        order(buyer).andExpect(status().isCreated());
    }

    @Test
    void 발매_전과_품절과_없는_상품은_줄을_서지_못한다() throws Exception {
        LoginMember buyer = member();
        Long before = product(new LimitedRelease(Instant.now().plus(Duration.ofDays(1)), 1), 9);
        mvc.perform(as(buyer, post("/api/queue/" + before))).andExpect(status().isConflict());
        addToCart(buyer, before).andExpect(jsonPath("$.message").value("아직 판매를 시작하지 않은 상품입니다."));
        mvc.perform(as(buyer, post("/api/queue/999999"))).andExpect(status().isNotFound());
        mvc.perform(as(buyer, post("/api/queue/" + product(OPENED, 0)))).andExpect(jsonPath("$.status").value("SOLD_OUT"));
    }

    @Test
    void 기다리는_동안_다_팔리면_알려_준다() throws Exception {
        Long id = product(OPENED, 1);
        LoginMember buyer = member();
        join(buyer, id);
        join(member(), id);
        QueueResponse waiting = join(member(), id);
        addToCart(buyer, id);
        // 앞사람이 나간 자리를 다른 회원이 채워, 다 팔린 뒤에도 기다리는 상태로 남게 합니다.
        redis.opsForZSet().add(key(id, "active"), "0", Double.MAX_VALUE);
        order(buyer).andExpect(status().isCreated());
        Thread.sleep(1100);
        assertThat(check(id, waiting).status()).isEqualTo(Status.SOLD_OUT);
    }

    @Test
    void 줄은_로그인해야_서고_순서는_대기표만으로_확인한다() throws Exception {
        Long id = product(OPENED, 9);
        mvc.perform(post("/api/queue/" + id).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/queue/" + id).with(csrf())).andExpect(status().isUnauthorized());
        QueueResponse place = join(member(), id);
        mvc.perform(get("/api/queue/" + id + "/tickets/" + place.ticket())).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ADMITTED"));
        mvc.perform(get("/api/queue/" + id + "/tickets/" + UUID.randomUUID())).andExpect(status().isNotFound());
    }

    private QueueResponse join(LoginMember member, Long productId) {
        return queueService.join(member.getId(), productId);
    }

    private QueueResponse check(Long productId, QueueResponse place) {
        return queueService.check(productId, place.ticket());
    }

    private ResultActions addToCart(LoginMember buyer, Long productId) throws Exception {
        Long optionId = productService.get(productId).options().getFirst().id();
        return mvc.perform(as(buyer, post("/api/cart"))
                .content("{\"optionId\":%d,\"quantity\":1}".formatted(optionId)));
    }

    private ResultActions order(LoginMember buyer) throws Exception {
        Long itemId = cartService.list(buyer.getId()).getFirst().id();
        return mvc.perform(as(buyer, post("/api/orders")).content("""
                {"cartItemIds":[%d],"receiverName":"테스터","phone":"010-0000-0000","address":"서울시 테스트로 1"}
                """.formatted(itemId)));
    }

    private static MockHttpServletRequestBuilder as(LoginMember member, MockHttpServletRequestBuilder request) {
        return request.with(user(member)).with(csrf()).contentType(MediaType.APPLICATION_JSON);
    }

    private static String key(Long productId, String name) {
        return "queue:{" + productId + "}:" + name;
    }

    private Long product(LimitedRelease release, int stock) {
        return productService.create(new ProductForm("소금창고", "대기열-" + UUID.randomUUID(), SubCategory.TSHIRT, "설명",
                10000, 0, "#000000"), List.of(new NewOption("M", stock)), release);
    }

    private LoginMember member() {
        String email = UUID.randomUUID() + "@example.com";
        memberService.signUp(email, "test-pass-1", "테스터");
        return memberService.loadUserByUsername(email);
    }
}
