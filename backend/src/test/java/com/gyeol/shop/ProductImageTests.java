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
import com.gyeol.shop.order.OrderService;
import com.gyeol.shop.product.AdminProductService;
import com.gyeol.shop.product.AdminProductService.NewOption;
import com.gyeol.shop.product.AdminProductService.ProductForm;
import com.gyeol.shop.product.SubCategory;
import com.gyeol.shop.wish.WishService;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ProductImageTests {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 1, 2, 3};

    @Autowired MockMvc mvc;
    @Autowired MemberService memberService;
    @Autowired AdminProductService productService;
    @Autowired CartService cartService;
    @Autowired OrderService orderService;
    @Autowired WishService wishService;

    @Test
    void 올린_사진은_누구나_보고_첫_사진이_대표가_된다() throws Exception {
        String name = "사진-" + UUID.randomUUID();
        Long id = product(name);
        mvc.perform(get("/api/products/" + id)).andExpect(jsonPath("$.product.imageId").isEmpty())
                .andExpect(jsonPath("$.imageIds").isEmpty());

        String first = add(id);
        String second = add(id);

        mvc.perform(get("/api/images/" + first)).andExpect(status().isOk())
                .andExpect(content().contentType("image/png")).andExpect(content().bytes(PNG))
                .andExpect(header().string("Cache-Control", containsString("max-age=3600")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        mvc.perform(get("/api/images/" + UUID.randomUUID())).andExpect(status().isNotFound());
        mvc.perform(head("/api/images/" + first)).andExpect(status().isOk());
        mvc.perform(head("/api/images/" + UUID.randomUUID())).andExpect(status().isNotFound());
        mvc.perform(get("/api/products/" + id)).andExpect(jsonPath("$.product.imageId").value(first))
                .andExpect(jsonPath("$.imageIds[1]").value(second));
        mvc.perform(get("/api/products").param("q", name)).andExpect(jsonPath("$.items[0].imageId").value(first));
    }

    @Test
    void 대표_사진을_바꾸고_지운다() throws Exception {
        LoginMember admin = admin();
        Long id = product("상품");
        String url = "/api/admin/products/" + id + "/images/";
        String first = add(id);
        String second = add(id);
        String third = add(id);

        mvc.perform(put(url + third + "/main").with(user(admin)).with(csrf())).andExpect(status().isNoContent());
        assertThat(productService.get(id).imageIds()).containsExactly(third, first, second);

        mvc.perform(delete(url + third).with(user(admin)).with(csrf())).andExpect(status().isNoContent());
        assertThat(productService.get(id).imageIds()).containsExactly(first, second);
        mvc.perform(get("/api/images/" + third)).andExpect(status().isNotFound());

        // 다른 상품의 사진은 이 상품 주소로 지울 수 없습니다.
        mvc.perform(delete(url + add(product("다른 상품"))).with(user(admin)).with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    void 관리자만_사진_파일만_열_장까지_올린다() throws Exception {
        Long id = product("상품");
        upload(id, member(), PNG).andExpect(status().isForbidden());
        // 이름과 형식을 사진으로 속여도 내용이 사진이 아니면 받지 않습니다.
        upload(id, admin(), "<script>alert(1)</script>".getBytes()).andExpect(status().isBadRequest());
        upload(id, admin(), new byte[0]).andExpect(status().isBadRequest());
        for (int i = 0; i < 10; i++) {
            add(id);
        }
        upload(id, admin(), PNG).andExpect(status().isConflict());
    }

    @Test
    void 찜과_장바구니에_보이고_지운_뒤에도_주문_내역에는_남는다() throws Exception {
        LoginMember buyer = member();
        Long id = product("상품");
        String imageId = add(id);
        wishService.add(buyer.getId(), id);
        assertThat(wishService.list(buyer.getId()).getFirst().imageId()).isEqualTo(imageId);
        cartService.add(buyer.getId(), productService.get(id).options().getFirst().id(), 1);
        var line = cartService.list(buyer.getId()).getFirst();
        assertThat(line.imageId()).isEqualTo(imageId);
        Long orderId = orderService.place(buyer.getId(), Set.of(line.id()), "테스터", "010-0000-0000",
                "서울시 테스트로 1", null, 0, null);

        productService.removeImage(id, imageId);

        assertThat(productService.get(id).imageIds()).isEmpty();
        assertThat(orderService.get(buyer.getId(), orderId).items().getFirst().imageId()).isEqualTo(imageId);
        mvc.perform(get("/api/images/" + imageId)).andExpect(status().isOk());
    }

    private String add(Long productId) {
        return productService.addImage(productId, file(PNG));
    }

    private ResultActions upload(Long productId, LoginMember member, byte[] content) throws Exception {
        return mvc.perform(multipart("/api/admin/products/" + productId + "/images").file(file(content))
                .with(user(member)).with(csrf()));
    }

    private static MockMultipartFile file(byte[] content) {
        return new MockMultipartFile("file", "photo.png", "image/png", content);
    }

    private Long product(String name) {
        return productService.create(new ProductForm("소금창고", name, SubCategory.TSHIRT, "설명", 10000, 0, "#000000"),
                List.of(new NewOption("M", 5)));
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
