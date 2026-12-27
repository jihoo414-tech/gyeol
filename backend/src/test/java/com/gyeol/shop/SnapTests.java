package com.gyeol.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.member.MemberService;
import com.gyeol.shop.product.*;
import com.gyeol.shop.snap.ReportReason;
import com.gyeol.shop.snap.SnapService;
import com.gyeol.shop.snap.SnapSort;
import com.gyeol.shop.snap.SnapStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class SnapTests {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 1, 2, 3};

    @Autowired MockMvc mvc;
    @Autowired MemberService memberService;
    @Autowired SnapService snapService;
    @Autowired BrandRepository brandRepository;
    @Autowired ProductRepository productRepository;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate transaction;

    @Test
    void 구매하지_않은_회원도_올리고_누구나_본다() throws Exception {
        LoginMember author = member("김하나");
        Product first = product();
        Product second = product();
        var upload = multipart("/api/snaps").file(photo(PNG)).param("content", " 겨울 코디 ")
                .param("productIds", second.getId() + "", first.getId() + "", second.getId() + "").with(csrf());
        mvc.perform(upload).andExpect(status().isUnauthorized());
        mvc.perform(upload.with(user(author))).andExpect(status().isCreated());

        Long id = snapService.mine(author.getId(), 0).items().getFirst().id();
        // 같은 상품을 두 번 골라도 한 번만, 고른 순서대로 보입니다.
        String imageId = snapService.detail(id, null).snap().imageId();
        mvc.perform(get("/api/snaps/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("겨울 코디"))
                .andExpect(jsonPath("$.snap.author").value("김**"))
                .andExpect(jsonPath("$.mine").value(false))
                .andExpect(jsonPath("$.products[*].id")
                        .value(contains(second.getId().intValue(), first.getId().intValue())));
        mvc.perform(get("/api/images/" + imageId)).andExpect(status().isOk());
        mvc.perform(get("/api/snaps/mine")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/snaps/999999")).andExpect(status().isNotFound());
        mvc.perform(get("/api/snaps").param("page", "-1")).andExpect(status().isBadRequest());

        // 판매를 중지한 상품은 빠지고 스냅은 남습니다.
        second.setOnSale(false);
        productRepository.save(second);
        assertThat(snapService.detail(id, null).products()).extracting("id").containsExactly(first.getId());
    }

    @Test
    void 사진과_상품과_내용을_확인한다() throws Exception {
        LoginMember author = member("테스터");
        Product product = product();
        Product stopped = product();
        stopped.setOnSale(false);
        productRepository.save(stopped);

        upload(author, "사진 아님".getBytes(), "", product.getId()).andExpect(status().isBadRequest());
        upload(author, PNG, "").andExpect(status().isBadRequest());
        upload(author, PNG, "", LongStream.rangeClosed(1, 11).boxed().toArray(Long[]::new)).andExpect(status().isBadRequest());
        upload(author, PNG, "가".repeat(501), product.getId()).andExpect(status().isBadRequest());
        upload(author, PNG, "", product.getId(), stopped.getId()).andExpect(status().isConflict());
        upload(author, PNG, "", 999999L).andExpect(status().isConflict());
        assertThat(snapService.mine(author.getId(), 0).totalItems()).isZero();
    }

    @Test
    void 상품별로_모아_보고_좋아요순으로_정렬한다() throws Exception {
        LoginMember author = member("테스터");
        Product product = product();
        Long old = snap(author, product);
        Long recent = snap(author, product);
        snap(author, product());
        mvc.perform(put("/api/snaps/" + old + "/like").with(csrf())).andExpect(status().isUnauthorized());
        for (int i = 0; i < 2; i++) {
            mvc.perform(put("/api/snaps/" + old + "/like").with(user(author)).with(csrf()))
                    .andExpect(status().isNoContent());
        }

        assertThat(snapService.list(product.getId(), SnapSort.NEWEST, 0).items())
                .extracting("id").containsExactly(recent, old);
        assertThat(snapService.list(product.getId(), SnapSort.POPULAR, 0).items())
                .extracting("id").containsExactly(old, recent);
        assertThat(snapService.detail(old, author).liked()).isTrue();
        assertThat(snapService.detail(old, member("테스터")).liked()).isFalse();
        assertThat(snapService.detail(old, null).snap().likeCount()).isEqualTo(1);

        mvc.perform(delete("/api/snaps/" + old + "/like").with(user(author)).with(csrf()))
                .andExpect(status().isNoContent());
        assertThat(snapService.detail(old, author).snap().likeCount()).isZero();
        assertThatThrownBy(() -> snapService.like(author, 999999L)).isInstanceOf(ApiException.class);
    }

    /** 스냅이 상품을 고른 순서로, 다른 작업이 반대 순서로 잠가 DB가 스냅 쪽을 되돌리는 상황입니다. */
    @Test
    void 상품을_바꾸는_작업과_겹쳐_실패하면_다시_시도하라고_안내한다() throws Exception {
        LoginMember author = member("테스터");
        Long first = product().getId();
        Long second = product().getId();
        try (var pool = Executors.newSingleThreadExecutor()) {
            var upload = transaction.execute(tx -> {
                // 바꾼 행이 많은 쪽을 남기므로 이 트랜잭션이 되돌려지지 않게 여러 번 바꿉니다.
                for (int i = 0; i < 200; i++) {
                    productRepository.changeSalesCount(second, 1);
                }
                var future = pool.submit(() -> upload(author, PNG, "", first, second));
                waitUntilLocked(first);
                productRepository.changeSalesCount(first, 1);
                return future;
            });
            upload.get().andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value("다른 요청과 겹쳤습니다. 다시 시도해 주세요."));
        }
        assertThat(snapService.mine(author.getId(), 0).totalItems()).isZero();
    }

    private void waitUntilLocked(Long productId) {
        String sql = "select id from product where id = ? for update skip locked";
        await().atMost(Duration.ofSeconds(10)).until(() -> jdbc.queryForList(sql, productId).isEmpty());
    }

    @Test
    void 올린_사람만_지우고_사진과_좋아요와_신고도_함께_지운다() throws Exception {
        LoginMember author = member("테스터");
        LoginMember other = member("테스터");
        Long id = snap(author, product());
        String imageId = snapService.detail(id, null).snap().imageId();
        snapService.like(other, id);
        snapService.report(other, id, ReportReason.ETC);

        mvc.perform(delete("/api/snaps/" + id).with(user(other)).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(delete("/api/snaps/" + id).with(user(author)).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/snaps/" + id)).andExpect(status().isNotFound());
        mvc.perform(get("/api/images/" + imageId)).andExpect(status().isNotFound());
    }

    @Test
    void 신고된_스냅을_관리자가_숨기고_되돌린다() throws Exception {
        LoginMember author = member("테스터");
        LoginMember reporter = member("테스터");
        LoginMember admin = admin();
        Product product = product();
        Long id = snap(author, product);

        report(author, id, "\"ETC\"").andExpect(status().isConflict());
        report(reporter, id, "null").andExpect(status().isBadRequest());
        report(reporter, id, "\"STOLEN\"").andExpect(status().isCreated());
        report(reporter, id, "\"STOLEN\"").andExpect(status().isConflict());
        // 신고만으로는 숨기지 않습니다.
        assertThat(snapService.detail(id, reporter).reported()).isTrue();
        assertThat(adminItem(SnapStatus.REPORTED, id).reports()).extracting("reason")
                .containsExactly(ReportReason.STOLEN);

        mvc.perform(get("/api/admin/snaps").with(user(author))).andExpect(status().isForbidden());
        review(author, id, true).andExpect(status().isForbidden());
        review(admin, id, true).andExpect(status().isNoContent());

        mvc.perform(get("/api/snaps/" + id)).andExpect(status().isNotFound());
        mvc.perform(put("/api/snaps/" + id + "/like").with(user(reporter)).with(csrf()))
                .andExpect(status().isNotFound());
        assertThat(snapService.list(product.getId(), SnapSort.NEWEST, 0).items()).isEmpty();
        // 올린 사람과 관리자는 숨겨진 것을 알 수 있습니다.
        assertThat(snapService.mine(author.getId(), 0).items().getFirst().hidden()).isTrue();
        assertThat(snapService.detail(id, author).snap().hidden()).isTrue();
        assertThat(snapService.detail(id, admin).snap().hidden()).isTrue();
        assertThat(adminItem(SnapStatus.REPORTED, id)).isNull();
        assertThat(adminItem(SnapStatus.HIDDEN, id).reports()).isEmpty();
        assertThat(adminItem(null, id)).isNotNull();

        review(admin, id, false).andExpect(status().isNoContent());
        mvc.perform(get("/api/snaps/" + id)).andExpect(status().isOk());
        // 이미 확인한 신고는 같은 사람이 다시 할 수 없습니다.
        report(reporter, id, "\"ETC\"").andExpect(status().isConflict());
    }

    @Test
    void 동시에_올리거나_좋아요를_눌러도_제한을_지킨다() throws Exception {
        LoginMember author = member("테스터");
        Product product = product();
        Long id = snap(author, product);
        for (int i = 0; i < 7; i++) {
            snap(author, product);
        }
        // 하루에 10개까지이므로 네 번 중 두 번만 성공합니다.
        assertThat(successes(() -> snap(author, product))).isEqualTo(2);
        assertThat(snapService.mine(author.getId(), 0).totalItems()).isEqualTo(10);

        assertThat(successes(() -> snapService.like(author, id))).isEqualTo(4);
        assertThat(snapService.detail(id, null).snap().likeCount()).isEqualTo(1);
        var others = new ConcurrentLinkedQueue<>(List.of(member("가"), member("나"), member("다"), member("라")));
        assertThat(successes(() -> snapService.like(others.remove(), id))).isEqualTo(4);
        assertThat(snapService.detail(id, null).snap().likeCount()).isEqualTo(5);
        assertThat(successes(() -> snapService.unlike(author.getId(), id))).isEqualTo(4);
        assertThat(snapService.detail(id, null).snap().likeCount()).isEqualTo(4);
    }

    /** 네 번 동시에 실행하고 성공한 수를 셉니다. ApiException이 아닌 오류는 테스트 실패로 처리합니다. */
    private static int successes(Runnable task) throws Exception {
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(4)) {
            var futures = IntStream.range(0, 4).mapToObj(i -> pool.submit(() -> {
                start.await();
                try {
                    task.run();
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

    private SnapService.AdminSnap adminItem(SnapStatus status, Long id) {
        return snapService.listAll(status, 0).items().stream()
                .filter(s -> s.snap().id().equals(id)).findFirst().orElse(null);
    }

    private ResultActions report(LoginMember member, Long id, String reason) throws Exception {
        return mvc.perform(post("/api/snaps/" + id + "/reports").with(user(member)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":" + reason + "}"));
    }

    private ResultActions review(LoginMember member, Long id, boolean hidden) throws Exception {
        return mvc.perform(put("/api/admin/snaps/" + id + "/hidden").with(user(member)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"hidden\":" + hidden + "}"));
    }

    private ResultActions upload(LoginMember member, byte[] file, String content, Long... productIds) throws Exception {
        return mvc.perform(multipart("/api/snaps").file(photo(file)).param("content", content)
                .param("productIds", Arrays.stream(productIds).map(String::valueOf).toArray(String[]::new))
                .with(user(member)).with(csrf()));
    }

    private Long snap(LoginMember author, Product product) {
        return snapService.upload(author.getId(), photo(PNG), "", List.of(product.getId()));
    }

    private static MockMultipartFile photo(byte[] content) {
        return new MockMultipartFile("file", "photo.png", "image/png", content);
    }

    private LoginMember admin() {
        String email = UUID.randomUUID() + "@example.com";
        memberService.createAdmin(email, "test-pass-1");
        return memberService.loadUserByUsername(email);
    }

    private LoginMember member(String name) {
        String email = UUID.randomUUID() + "@example.com";
        memberService.signUp(email, "test-pass-1", name);
        return memberService.loadUserByUsername(email);
    }

    private Product product() {
        Brand brand = brandRepository.save(new Brand("테스트-" + UUID.randomUUID().toString().substring(0, 8)));
        Product product = Product.builder().brand(brand).name("테스트 상품").subCategory(SubCategory.TSHIRT)
                .description("테스트").listPrice(10000).discountRate(10).colorHex("#000000")
                .createdAt(Instant.now()).build();
        product.addOption("M", 10);
        return productRepository.save(product);
    }
}
