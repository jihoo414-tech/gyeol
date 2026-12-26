package com.gyeol.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.gyeol.shop.address.AddressService;
import com.gyeol.shop.address.AddressService.AddressResponse;
import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.member.MemberService;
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
import org.springframework.test.web.servlet.MockMvc;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class AddressTests {

    private static final String BODY = """
            {"receiverName":" 김하나 ","phone":"010-1234-5678","address":" 서울시 테스트로 1 "}""";

    @Autowired MockMvc mvc;
    @Autowired MemberService memberService;
    @Autowired AddressService addressService;

    @Test
    void 배송지를_추가하고_고치고_지운다() throws Exception {
        LoginMember member = member();
        mvc.perform(get("/api/addresses")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/addresses").with(user(member)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isCreated());
        mvc.perform(get("/api/addresses").with(user(member)))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].receiverName").value("김하나"))
                .andExpect(jsonPath("$[0].address").value("서울시 테스트로 1"))
                .andExpect(jsonPath("$[0].isDefault").value(true));

        Long id = addressService.list(member.getId()).getFirst().id();
        mvc.perform(put("/api/addresses/" + id).with(user(member)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(BODY.replace("테스트로 1", "테스트로 2")))
                .andExpect(status().isNoContent());
        assertThat(addressService.list(member.getId())).containsExactly(
                new AddressResponse(id, "김하나", "010-1234-5678", "서울시 테스트로 2", true));

        mvc.perform(delete("/api/addresses/" + id).with(user(member)).with(csrf())).andExpect(status().isNoContent());
        assertThat(addressService.list(member.getId())).isEmpty();
    }

    @Test
    void 기본_배송지는_늘_하나다() throws Exception {
        LoginMember member = member();
        Long first = add(member);
        Long second = add(member);
        Long third = add(member);
        assertDefaultFirst(member, first, third, second);

        mvc.perform(put("/api/addresses/" + second + "/default").with(user(member)).with(csrf()))
                .andExpect(status().isNoContent());
        assertDefaultFirst(member, second, third, first);

        // 기본이 아닌 것을 지우면 그대로이고, 기본을 지우면 가장 최근에 추가한 배송지가 이어받습니다.
        addressService.delete(member.getId(), first);
        assertDefaultFirst(member, second, third);
        addressService.delete(member.getId(), second);
        assertDefaultFirst(member, third);
    }

    @Test
    void 남의_배송지는_보거나_바꿀_수_없다() throws Exception {
        LoginMember owner = member();
        LoginMember other = member();
        Long id = add(owner);
        add(other);
        var before = addressService.list(owner.getId());

        mvc.perform(put("/api/addresses/" + id).with(user(other)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isNotFound());
        mvc.perform(put("/api/addresses/" + id + "/default").with(user(other)).with(csrf()))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/addresses/" + id).with(user(other)).with(csrf())).andExpect(status().isNotFound());

        assertThat(addressService.list(owner.getId())).isEqualTo(before);
        assertThat(addressService.list(other.getId())).extracting(AddressResponse::id).doesNotContain(id);
    }

    @Test
    void 입력값과_저장_개수를_확인한다() throws Exception {
        LoginMember member = member();
        for (String body : new String[] {
                BODY.replace("김하나", ""), BODY.replace("010-1234-5678", "1234"),
                BODY.replace("서울시 테스트로 1", ""), BODY.replace("서울시 테스트로 1", "가".repeat(201))}) {
            mvc.perform(post("/api/addresses").with(user(member)).with(csrf())
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        }
        for (int i = 0; i < 20; i++) {
            add(member);
        }
        assertThatThrownBy(() -> add(member)).isInstanceOf(ApiException.class).hasMessageContaining("20개까지");
    }

    @Test
    void 첫_배송지를_동시에_추가해도_기본은_하나다() throws Exception {
        LoginMember member = member();
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(4)) {
            var futures = IntStream.range(0, 4).mapToObj(i -> pool.submit(() -> {
                start.await();
                return add(member);
            })).toList();
            start.countDown();
            for (var future : futures) {
                future.get();
            }
        }
        var addresses = addressService.list(member.getId());
        assertThat(addresses).hasSize(4);
        assertThat(addresses).filteredOn(AddressResponse::isDefault).hasSize(1);
    }

    /** 목록 순서와, 맨 앞 하나만 기본인지를 함께 확인합니다. */
    private void assertDefaultFirst(LoginMember member, Long... ids) {
        var addresses = addressService.list(member.getId());
        assertThat(addresses).extracting(AddressResponse::id).containsExactly(ids);
        assertThat(addresses).filteredOn(AddressResponse::isDefault).extracting(AddressResponse::id).containsExactly(ids[0]);
    }

    private Long add(LoginMember member) {
        return addressService.add(member.getId(), "테스터", "010-0000-0000", "서울시 테스트로 1");
    }

    private LoginMember member() {
        String email = UUID.randomUUID() + "@example.com";
        memberService.signUp(email, "test-pass-1", "테스터");
        return memberService.loadUserByUsername(email);
    }
}
