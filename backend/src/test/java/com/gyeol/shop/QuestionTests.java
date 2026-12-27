package com.gyeol.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.member.MemberService;
import com.gyeol.shop.product.*;
import com.gyeol.shop.question.QuestionService;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class QuestionTests {

    @Autowired MockMvc mvc;
    @Autowired MemberService memberService;
    @Autowired QuestionService questionService;
    @Autowired BrandRepository brandRepository;
    @Autowired ProductRepository productRepository;

    @Test
    void 구매하지_않아도_로그인하면_문의하고_누구나_볼_수_있다() throws Exception {
        Long productId = product();
        String body = ask(productId, " 언제 입고되나요? ", false);
        mvc.perform(post("/api/questions").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());

        LoginMember asker = member();
        send(post("/api/questions"), asker, body).andExpect(status().isCreated());
        mvc.perform(get(url(productId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].content").value("언제 입고되나요?"))
                .andExpect(jsonPath("$.items[0].author").value("김**"))
                .andExpect(jsonPath("$.items[0].answered").value(false))
                .andExpect(jsonPath("$.items[0].mine").value(false));
        mvc.perform(get(url(productId)).with(user(asker))).andExpect(jsonPath("$.items[0].mine").value(true));
    }

    @Test
    void 비밀글은_쓴_사람과_관리자만_내용과_답변을_본다() throws Exception {
        Long productId = product();
        LoginMember asker = member();
        LoginMember admin = admin();
        Long id = questionService.ask(asker.getId(), productId, "제 키에 맞을까요?", true);
        questionService.answer(id, "M을 권합니다.");

        for (var request : new MockHttpServletRequestBuilder[] {
                get(url(productId)), get(url(productId)).with(user(member()))}) {
            mvc.perform(request)
                    .andExpect(jsonPath("$.items[0].secret").value(true))
                    .andExpect(jsonPath("$.items[0].answered").value(true))
                    .andExpect(jsonPath("$.items[0].content").isEmpty())
                    .andExpect(jsonPath("$.items[0].answer").isEmpty());
        }
        for (LoginMember reader : new LoginMember[] {asker, admin}) {
            mvc.perform(get(url(productId)).with(user(reader)))
                    .andExpect(jsonPath("$.items[0].content").value("제 키에 맞을까요?"))
                    .andExpect(jsonPath("$.items[0].answer").value("M을 권합니다."));
        }
    }

    @Test
    void 관리자만_답하고_답변을_고칠_수_있다() throws Exception {
        LoginMember asker = member();
        LoginMember admin = admin();
        Long id = questionService.ask(asker.getId(), product(), "세탁은 어떻게 하나요?", false);
        String url = "/api/admin/questions/" + id + "/answer";

        send(put(url), asker, "{\"answer\":\"찬물\"}").andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/questions").with(user(asker))).andExpect(status().isForbidden());
        send(put(url), admin, "{\"answer\":\" \"}").andExpect(status().isBadRequest());
        send(put("/api/admin/questions/999999/answer"), admin, "{\"answer\":\"찬물\"}").andExpect(status().isNotFound());

        send(put(url), admin, "{\"answer\":\"찬물에 빨아 주세요.\"}").andExpect(status().isNoContent());
        var first = questionService.mine(asker, 0).items().getFirst().question();
        assertThat(first.answer()).isEqualTo("찬물에 빨아 주세요.");
        send(put(url), admin, "{\"answer\":\"손빨래해 주세요.\"}").andExpect(status().isNoContent());
        var second = questionService.mine(asker, 0).items().getFirst().question();
        assertThat(second.answer()).isEqualTo("손빨래해 주세요.");
        assertThat(second.answeredAt()).isEqualTo(first.answeredAt());
    }

    @Test
    void 관리자는_답변_여부로_거르고_기다리는_문의는_오래된_것부터_본다() throws Exception {
        LoginMember asker = member();
        LoginMember admin = admin();
        Long productId = product();
        Long older = questionService.ask(asker.getId(), productId, "첫째", true);
        Long answered = questionService.ask(asker.getId(), productId, "둘째", false);
        Long newer = questionService.ask(asker.getId(), productId, "셋째", false);
        questionService.answer(answered, "답변");

        // 다른 테스트의 문의가 섞여 있어 이 상품의 문의만 골라 순서를 봅니다.
        assertThat(adminIds(admin, false, productId)).containsExactly(older, newer);
        assertThat(adminIds(admin, true, productId)).containsExactly(answered);
        assertThat(adminIds(admin, null, productId)).containsExactly(newer, answered, older);
    }

    @Test
    void 문의는_쓴_사람만_지우고_내_문의에는_내_것만_나온다() throws Exception {
        LoginMember asker = member();
        LoginMember other = member();
        Long productId = product();
        Long first = questionService.ask(asker.getId(), productId, "첫째", false);
        Long second = questionService.ask(asker.getId(), product(), "둘째", true);
        questionService.ask(other.getId(), productId, "남의 문의", false);

        mvc.perform(get("/api/questions/mine")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/questions/mine").with(user(asker)))
                .andExpect(jsonPath("$.items[*].question.id").value(contains(second.intValue(), first.intValue())))
                .andExpect(jsonPath("$.items[1].productId").value(productId))
                .andExpect(jsonPath("$.items[1].productName").value("테스트 상품"));

        send(delete("/api/questions/" + first), other, "").andExpect(status().isNotFound());
        send(delete("/api/questions/" + first), asker, "").andExpect(status().isNoContent());
        send(delete("/api/questions/" + first), asker, "").andExpect(status().isNotFound());
        assertThat(questionService.mine(asker, 0).totalItems()).isEqualTo(1);
    }

    @Test
    void 내용을_확인하고_없거나_판매를_멈춘_상품에는_문의할_수_없다() throws Exception {
        LoginMember asker = member();
        Long productId = product();
        for (String content : new String[] {"  ", "가".repeat(1001)}) {
            send(post("/api/questions"), asker, ask(productId, content, false)).andExpect(status().isBadRequest());
        }
        send(post("/api/questions"), asker, ask(999999L, "질문", false)).andExpect(status().isNotFound());
        mvc.perform(get(url(999999L))).andExpect(status().isNotFound());
        mvc.perform(get(url(productId)).param("page", "-1")).andExpect(status().isBadRequest());

        Product product = productRepository.findById(productId).orElseThrow();
        product.setOnSale(false);
        productRepository.save(product);
        send(post("/api/questions"), asker, ask(productId, "질문", false)).andExpect(status().isNotFound());
    }

    private List<Long> adminIds(LoginMember admin, Boolean answered, Long productId) {
        var ids = new ArrayList<Long>();
        int page = 0;
        int totalPages;
        do {
            var result = questionService.listAll(admin, null, answered, page++);
            result.items().stream().filter(q -> q.productId().equals(productId))
                    .forEach(q -> ids.add(q.question().id()));
            totalPages = result.totalPages();
        } while (page < totalPages);
        return ids;
    }

    private ResultActions send(MockHttpServletRequestBuilder request, LoginMember member, String body)
            throws Exception {
        return mvc.perform(request.with(user(member)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static String ask(Long productId, String content, boolean secret) {
        return "{\"productId\":%d,\"content\":\"%s\",\"secret\":%b}".formatted(productId, content, secret);
    }

    private static String url(Long productId) {
        return "/api/products/" + productId + "/questions";
    }

    private LoginMember member() {
        String email = UUID.randomUUID() + "@example.com";
        memberService.signUp(email, "test-pass-1", "김하나");
        return memberService.loadUserByUsername(email);
    }

    private LoginMember admin() {
        String email = UUID.randomUUID() + "@example.com";
        memberService.createAdmin(email, "test-pass-1");
        return memberService.loadUserByUsername(email);
    }

    private Long product() {
        Brand brand = brandRepository.save(new Brand("테스트-" + UUID.randomUUID().toString().substring(0, 8)));
        return productRepository.save(Product.builder().brand(brand).name("테스트 상품").subCategory(SubCategory.TSHIRT)
                .description("테스트").listPrice(10000).discountRate(10).colorHex("#000000")
                .createdAt(Instant.now()).build()).getId();
    }
}
