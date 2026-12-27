package com.gyeol.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.gyeol.shop.cart.CartService;
import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.member.MemberService;
import com.gyeol.shop.order.OrderService;
import com.gyeol.shop.product.*;
import com.gyeol.shop.review.ReviewService;
import com.gyeol.shop.review.ReviewSort;
import com.gyeol.shop.wish.WishService;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ReviewWishTests {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 1, 2, 3};

    @Autowired MockMvc mvc;
    @Autowired MemberService memberService;
    @Autowired CartService cartService;
    @Autowired OrderService orderService;
    @Autowired ReviewService reviewService;
    @Autowired WishService wishService;
    @Autowired BrandRepository brandRepository;
    @Autowired ProductRepository productRepository;

    @Test
    void 구매한_회원만_상품마다_리뷰를_하나_쓴다() throws Exception {
        Product product = product();
        LoginMember buyer = member("김하나");
        String body = """
                {"productId":%d,"rating":4,"content":" 품이 넉넉해요 "}""".formatted(product.getId());

        mvc.perform(post("/api/reviews").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        write(buyer, body).andExpect(status().isForbidden());

        buy(buyer, product);
        write(buyer, body).andExpect(status().isCreated());
        write(buyer, body).andExpect(status().isConflict());

        // 목록은 로그인 없이 볼 수 있고 이름은 가려집니다.
        mvc.perform(get("/api/products/" + product.getId() + "/reviews"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.averageRating").value(4.0))
                .andExpect(jsonPath("$.reviews.totalItems").value(1))
                .andExpect(jsonPath("$.reviews.items[0].content").value("품이 넉넉해요"))
                .andExpect(jsonPath("$.reviews.items[0].author").value("김**"));
    }

    @Test
    void 별점과_내용을_확인하고_없는_상품은_404를_준다() throws Exception {
        Product product = product();
        LoginMember buyer = member("테스터");
        buy(buyer, product);
        for (String fields : new String[] {
                "\"rating\":0,\"content\":\"좋아요\"", "\"rating\":6,\"content\":\"좋아요\"",
                "\"rating\":5,\"content\":\"  \"", "\"rating\":5,\"content\":\"" + "가".repeat(1001) + "\""}) {
            write(buyer, "{\"productId\":" + product.getId() + "," + fields + "}").andExpect(status().isBadRequest());
        }
        mvc.perform(get("/api/products/999999/reviews")).andExpect(status().isNotFound());
        mvc.perform(get("/api/products/" + product.getId() + "/reviews").param("page", "-1"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/products/" + product.getId() + "/reviews"))
                .andExpect(jsonPath("$.averageRating").isEmpty())
                .andExpect(jsonPath("$.reviews.totalItems").value(0));
    }

    @Test
    void 리뷰는_쓴_사람만_고치고_지운다() throws Exception {
        Product product = product();
        LoginMember author = member("테스터");
        LoginMember other = member("테스터");
        buy(author, product);
        buy(other, product);
        Long id = reviewService.write(author.getId(), product.getId(), 5, "좋아요");
        reviewService.write(other.getId(), product.getId(), 2, "작아요");
        String edited = "{\"rating\":3,\"content\":\"보통이에요\"}";

        mvc.perform(put("/api/reviews/" + id).with(user(other)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(edited)).andExpect(status().isNotFound());
        mvc.perform(delete("/api/reviews/" + id).with(user(other)).with(csrf())).andExpect(status().isNotFound());

        mvc.perform(put("/api/reviews/" + id).with(user(author)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(edited)).andExpect(status().isNoContent());
        assertThat(reviewService.mine(author.getId(), product.getId()).review().content()).isEqualTo("보통이에요");
        assertThat(reviewService.list(product.getId(), ReviewSort.NEWEST, 0).averageRating()).isEqualTo(2.5);

        mvc.perform(delete("/api/reviews/" + id).with(user(author)).with(csrf())).andExpect(status().isNoContent());
        var mine = reviewService.mine(author.getId(), product.getId());
        assertThat(mine.review()).isNull();
        assertThat(mine.purchased()).isTrue();
    }

    @Test
    void 리뷰를_별점순으로_보고_상품에는_평균과_개수가_나온다() throws Exception {
        Product product = product();
        String url = "/api/products/" + product.getId();
        mvc.perform(get(url))
                .andExpect(jsonPath("$.product.averageRating").isEmpty())
                .andExpect(jsonPath("$.product.reviewCount").value(0));

        LoginMember last = null;
        for (int rating : new int[] {3, 5, 1, 5}) {
            last = member("테스터");
            buy(last, product);
            reviewService.write(last.getId(), product.getId(), rating, rating + "점");
        }
        Long lastId = reviewService.mine(last.getId(), product.getId()).review().id();

        expectRatings(mvc.perform(get(url + "/reviews")), 5, 1, 5, 3);
        expectRatings(mvc.perform(get(url + "/reviews").param("sort", "RATING_ASC")), 1, 3, 5, 5);
        // 별점이 같으면 나중에 쓴 리뷰가 앞에 옵니다.
        expectRatings(mvc.perform(get(url + "/reviews").param("sort", "RATING_DESC")), 5, 5, 3, 1)
                .andExpect(jsonPath("$.reviews.items[0].id").value(lastId));
        mvc.perform(get(url + "/reviews").param("sort", "WRONG")).andExpect(status().isBadRequest());

        // 상세, 목록, 찜, 랭킹이 모두 같은 값을 씁니다.
        mvc.perform(get(url))
                .andExpect(jsonPath("$.product.averageRating").value(3.5))
                .andExpect(jsonPath("$.product.reviewCount").value(4));
        mvc.perform(get("/api/products").param("q", product.getBrand().getName()))
                .andExpect(jsonPath("$.items[0].averageRating").value(3.5))
                .andExpect(jsonPath("$.items[0].reviewCount").value(4));
        wishService.add(last.getId(), product.getId());
        assertThat(wishService.list(last.getId()).getFirst().reviewCount()).isEqualTo(4);

        reviewService.delete(last.getId(), lastId);
        mvc.perform(get(url))
                .andExpect(jsonPath("$.product.averageRating").value(3.0))
                .andExpect(jsonPath("$.product.reviewCount").value(3));
    }

    @Test
    void 리뷰를_동시에_등록해도_하나만_남는다() throws Exception {
        Product product = product();
        LoginMember buyer = member("테스터");
        buy(buyer, product);
        assertThat(successes(() -> reviewService.write(buyer.getId(), product.getId(), 5, "좋아요"))).isEqualTo(1);
        assertThat(reviewService.list(product.getId(), ReviewSort.NEWEST, 0).reviews().totalItems()).isEqualTo(1);
    }

    @Test
    void 리뷰를_쓴_사람만_사진을_올리고_지운다() throws Exception {
        Product product = product();
        LoginMember author = member("테스터");
        buy(author, product);
        Long id = reviewService.write(author.getId(), product.getId(), 5, "좋아요");
        String url = "/api/reviews/" + id + "/images";

        mvc.perform(multipart(url).file(photo(PNG)).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(multipart(url).file(photo(PNG)).with(user(member("테스터"))).with(csrf()))
                .andExpect(status().isNotFound());
        mvc.perform(multipart(url).file(photo("사진 아님".getBytes())).with(user(author)).with(csrf()))
                .andExpect(status().isBadRequest());
        mvc.perform(multipart(url).file(photo(PNG)).with(user(author)).with(csrf())).andExpect(status().isCreated());
        String second = reviewService.addImage(author.getId(), id, photo(PNG));

        // 리뷰를 고쳐도 사진은 그대로 있고, 로그인하지 않아도 보입니다.
        reviewService.edit(author.getId(), id, 4, "괜찮아요");
        mvc.perform(get("/api/products/" + product.getId() + "/reviews"))
                .andExpect(jsonPath("$.reviews.items[0].imageIds.length()").value(2))
                .andExpect(jsonPath("$.reviews.items[0].imageIds[1]").value(second));
        mvc.perform(get("/api/images/" + second)).andExpect(status().isOk());

        mvc.perform(delete(url + "/" + second).with(user(member("테스터"))).with(csrf()))
                .andExpect(status().isNotFound());
        for (int expected : new int[] {204, 404}) {
            mvc.perform(delete(url + "/" + second).with(user(author)).with(csrf()))
                    .andExpect(status().is(expected));
        }
        mvc.perform(get("/api/images/" + second)).andExpect(status().isNotFound());

        // 리뷰를 지우면 남은 사진 파일도 지웁니다.
        String first = reviewService.mine(author.getId(), product.getId()).review().imageIds().getFirst();
        reviewService.delete(author.getId(), id);
        mvc.perform(get("/api/images/" + first)).andExpect(status().isNotFound());
    }

    @Test
    void 사진을_동시에_올려도_다섯_장을_넘지_않는다() throws Exception {
        Product product = product();
        LoginMember author = member("테스터");
        buy(author, product);
        Long id = reviewService.write(author.getId(), product.getId(), 5, "좋아요");
        for (int i = 0; i < 3; i++) {
            reviewService.addImage(author.getId(), id, photo(PNG));
        }
        assertThat(successes(() -> reviewService.addImage(author.getId(), id, photo(PNG)))).isEqualTo(2);
        assertThat(reviewService.mine(author.getId(), product.getId()).review().imageIds()).hasSize(5);
    }

    @Test
    void 찜은_여러_번_눌러도_하나이고_회원마다_따로_보인다() throws Exception {
        LoginMember member = member("테스터");
        Product first = product();
        Product second = product();
        mvc.perform(get("/api/wishes")).andExpect(status().isUnauthorized());
        for (Product product : new Product[] {first, second, first}) {
            mvc.perform(put("/api/wishes/" + product.getId()).with(user(member)).with(csrf()))
                    .andExpect(status().isNoContent());
        }
        mvc.perform(put("/api/wishes/999999").with(user(member)).with(csrf())).andExpect(status().isNotFound());
        mvc.perform(get("/api/wishes/ids").with(user(member)))
                .andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/api/wishes").with(user(member)))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(second.getId()));
        assertThat(wishService.list(member("테스터").getId())).isEmpty();

        for (int i = 0; i < 2; i++) {
            mvc.perform(delete("/api/wishes/" + first.getId()).with(user(member)).with(csrf()))
                    .andExpect(status().isNoContent());
        }
        assertThat(wishService.list(member.getId())).hasSize(1);
    }

    @Test
    void 동시에_찜해도_오류_없이_하나만_남는다() throws Exception {
        LoginMember member = member("테스터");
        Product product = product();
        assertThat(successes(() -> wishService.add(member.getId(), product.getId()))).isEqualTo(4);
        assertThat(wishService.list(member.getId())).hasSize(1);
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

    private static MockMultipartFile photo(byte[] content) {
        return new MockMultipartFile("file", "photo.png", "image/png", content);
    }

    private static ResultActions expectRatings(ResultActions result, Integer... ratings) throws Exception {
        return result.andExpect(status().isOk())
                .andExpect(jsonPath("$.reviews.items[*].rating").value(contains(ratings)));
    }

    private ResultActions write(LoginMember member, String body) throws Exception {
        return mvc.perform(post("/api/reviews").with(user(member)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private void buy(LoginMember buyer, Product product) {
        cartService.add(buyer.getId(), product.getOptions().getFirst().getId(), 1);
        orderService.place(buyer.getId(), Set.of(cartService.list(buyer.getId()).getFirst().id()),
                "테스터", "010-0000-0000", "서울시 테스트로 1", null, 0, null);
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
