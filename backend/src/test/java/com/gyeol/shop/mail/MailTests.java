package com.gyeol.shop.mail;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.gyeol.shop.MailpitConfiguration;
import com.gyeol.shop.MailpitConfiguration.MailpitContainer;
import com.gyeol.shop.TestcontainersConfiguration;
import com.gyeol.shop.mail.MailOutbox.Claimed;
import com.gyeol.shop.mail.MailOutbox.MailResponse;
import com.gyeol.shop.member.MemberService;
import com.gyeol.shop.product.AdminProductService;
import com.gyeol.shop.product.AdminProductService.NewOption;
import com.gyeol.shop.product.AdminProductService.ProductForm;
import com.gyeol.shop.product.SubCategory;
import com.gyeol.shop.restock.RestockAlertService;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

/** 메일 서버가 거절하거나 멈추는 상황은 Mailpit의 실패 기능과 틀린 포트로 만듭니다. 예약 실행은 끄고 직접 부릅니다. */
@Import({TestcontainersConfiguration.class, MailpitConfiguration.class})
@SpringBootTest(properties = "app.mail.poll-interval=1d")
@AutoConfigureMockMvc
class MailTests {

    private static final String URL = "/api/admin/mails";

    @Autowired MockMvc mvc;
    @Autowired MemberService memberService;
    @Autowired AdminProductService productService;
    @Autowired RestockAlertService alertService;
    @Autowired MailOutbox outbox;
    @Autowired MailDispatcher dispatcher;
    @Autowired JavaMailSenderImpl mailSender;
    @Autowired MailMetrics metrics;
    @Autowired MeterRegistry registry;
    @Autowired JdbcClient jdbcClient;
    @Autowired TransactionTemplate transaction;
    @Autowired MailpitContainer mailpit;

    private RestClient mailpitApi;
    private int mailPort;

    @BeforeEach
    void setUp() {
        mailpitApi = RestClient.create(mailpit.getWebUrl() + "/api/v1");
        mailPort = mailpit.getSmtpPort();
        jdbcClient.sql("delete from mail_message").update();
        mailpitApi.delete().uri("/messages").retrieve().toBodilessEntity();
    }

    @AfterEach
    void recover() {
        mailSender.setPort(mailPort);
        acceptRecipients();
    }

    @Test
    void 재고가_들어오면_신청한_사람마다_메일을_한_통씩_보낸다() {
        String first = member();
        String second = member();
        Long optionId = soldOutOption("니트\n조끼");
        request(first, optionId);
        request(second, optionId);

        productService.adjustStock(optionId, 3);
        assertThat(received()).isEmpty();
        sendDue();
        assertThat(received()).extracting(m -> m.at("/To/0/Address").asString())
                .containsExactlyInAnyOrder(first, second);
        JsonNode mail = received().getFirst();
        assertThat(mail.get("Subject").asString()).startsWith("[결] 니트 조끼").endsWith("M 사이즈가 다시 들어왔습니다");
        assertThat(mailpitApi.get().uri("/message/{id}", mail.get("ID").asString()).retrieve().body(JsonNode.class)
                .get("Text").asString()).contains("http://localhost:3000/products/");

        // 재고가 더 들어와도 이미 알린 신청에는 다시 보내지 않습니다.
        productService.adjustStock(optionId, 1);
        sendDue();
        assertThat(received()).hasSize(2);
        assertThat(mails()).hasSize(2).allMatch(m -> m.status() == MailStatus.SENT && m.sentAt() != null);
    }

    @Test
    void 이메일을_인증하지_않은_회원에게는_메일을_보내지_않는다() {
        String verified = member();
        String unverified = UUID.randomUUID() + "@example.com";
        memberService.signUp(unverified, "test-pass-1", "테스터");
        Long optionId = soldOutOption("셔츠");
        request(verified, optionId);
        request(unverified, optionId);
        productService.adjustStock(optionId, 1);
        assertThat(only().recipient()).isEqualTo(verified);
    }

    @Test
    void 기한이_있는_메일은_지나면_보내지_않고_보낸_뒤에는_본문을_지운다() {
        transaction.executeWithoutResult(tx -> {
            outbox.enqueue(List.of("late@example.com"), "제목", "번호 1", Duration.ofMinutes(10));
            outbox.enqueue(List.of("ok@example.com"), "제목", "번호 2", Duration.ofMinutes(10));
        });
        enqueue("always@example.com");
        jdbcClient.sql("""
                update mail_message set expires_at = expires_at - interval 10 minute
                where recipient = 'late@example.com'""").update();
        sendDue();
        assertThat(received()).extracting(m -> m.at("/To/0/Address").asString())
                .containsExactlyInAnyOrder("ok@example.com", "always@example.com");
        assertThat(mails()).filteredOn(m -> m.status() == MailStatus.FAILED).singleElement()
                .satisfies(m -> assertThat(m.lastError()).contains("시간이 지나"));
        assertThat(jdbcClient.sql("select body from mail_message where body <> ''").query(String.class).list())
                .containsExactly("본문");
    }

    @Test
    void 재고_변경이_취소되면_메일도_나가지_않는다() {
        Long optionId = soldOutOption("셔츠");
        request(member(), optionId);
        transaction.executeWithoutResult(tx -> {
            productService.adjustStock(optionId, 1);
            assertThat(mails()).hasSize(1);
            tx.setRollbackOnly();
        });
        sendDue();
        assertThat(mails()).isEmpty();
        assertThat(received()).isEmpty();
    }

    @Test
    void 보내지_못한_메일_수와_밀린_시간을_지표로_센다() {
        enqueue("a@example.com", "b@example.com", "c@example.com");
        jdbcClient.sql("update mail_message set status = 'FAILED' where recipient = 'c@example.com'").update();
        jdbcClient.sql("""
                update mail_message set created_at = utc_timestamp(6) - interval 1 hour
                where recipient in ('a@example.com', 'c@example.com')""").update();
        metrics.refresh();
        assertThat(registry.get("gyeol.mail.messages").tag("status", "pending").gauge().value()).isEqualTo(2);
        assertThat(registry.get("gyeol.mail.messages").tag("status", "failed").gauge().value()).isEqualTo(1);
        assertThat(registry.get("gyeol.mail.oldest.pending").gauge().value()).isBetween(3600.0, 3660.0);

        jdbcClient.sql("delete from mail_message").update();
        metrics.refresh();
        assertThat(registry.get("gyeol.mail.oldest.pending").gauge().value()).isZero();
    }

    @Test
    void 메일_서버에_연결하지_못하면_한_통만_시도하고_살아나면_모두_보낸다() {
        enqueue("a@example.com", "b@example.com", "c@example.com");
        mailSender.setPort(1);
        sendDue();
        assertThat(mails()).allMatch(m -> m.status() == MailStatus.PENDING)
                .extracting(MailResponse::attempts).containsExactlyInAnyOrder(1, 0, 0);
        var failed = mails().stream().filter(m -> m.attempts() == 1).findFirst().orElseThrow();
        assertThat(failed.lastError()).isNotBlank();
        assertThat(failed.nextAttemptAt()).isBetween(Instant.now().plusSeconds(30), Instant.now().plusSeconds(90));

        mailSender.setPort(mailPort);
        sendDue();
        assertThat(received()).hasSize(2);
        makeDue();
        sendDue();
        assertThat(received()).hasSize(3);
        assertThat(mails()).allMatch(m -> m.status() == MailStatus.SENT && m.lastError() == null);
    }

    @Test
    void 잠깐_거절되면_간격을_늘리며_다시_보내고_여섯_번째에_포기한다() {
        enqueue("busy@example.com");
        rejectRecipients(451);
        for (long seconds : new long[] {60, 300, 1800, 7200, 21600}) {
            makeDue();
            sendDue();
            assertThat(only().status()).isEqualTo(MailStatus.PENDING);
            assertThat(Duration.between(Instant.now(), only().nextAttemptAt()).toSeconds())
                    .isBetween(seconds - 30, seconds);
        }
        makeDue();
        sendDue();
        assertThat(only().status()).isEqualTo(MailStatus.FAILED);
        assertThat(only().attempts()).isEqualTo(6);
        assertThat(only().lastError()).contains("451");
        assertThat(only().nextAttemptAt()).isNull();
    }

    @Test
    void 없는_주소는_다시_보내지_않고_나머지는_계속_보낸다() {
        enqueue("none@example.com", "other@example.com");
        rejectRecipients(550);
        sendDue();
        assertThat(mails()).allMatch(m -> m.status() == MailStatus.FAILED && m.attempts() == 1);

        jdbcClient.sql("delete from mail_message").update();
        acceptRecipients();
        enqueue("not an address", "good@example.com");
        sendDue();
        assertThat(mails()).extracting(MailResponse::status)
                .containsExactlyInAnyOrder(MailStatus.FAILED, MailStatus.SENT);
    }

    @Test
    void 보내다가_서버가_꺼지면_제한_시간이_지난_뒤_다시_보낸다() {
        enqueue("crash@example.com");
        // 메일을 집기만 하고 결과를 남기지 못한 상태입니다.
        claim();
        sendDue();
        assertThat(received()).isEmpty();
        assertThat(only().attempts()).isEqualTo(1);

        makeDue();
        sendDue();
        assertThat(received()).hasSize(1);
        assertThat(only().status()).isEqualTo(MailStatus.SENT);
    }

    @Test
    void 보낼_때마다_서버가_꺼지면_여섯_번_뒤에_멈춘다() {
        enqueue("crash@example.com");
        for (int i = 0; i < 6; i++) {
            makeDue();
            claim();
        }
        makeDue();
        sendDue();
        assertThat(received()).isEmpty();
        assertThat(only().status()).isEqualTo(MailStatus.FAILED);
    }

    @Test
    void 늦게_끝난_서버의_결과가_다시_집은_서버의_결과를_덮지_않는다() {
        enqueue("slow@example.com");
        Claimed slow = claim();
        makeDue();
        sendDue();
        outbox.markFailed(slow, "늦은 실패", true);
        assertThat(only().status()).isEqualTo(MailStatus.SENT);
    }

    @Test
    void 서버_여러_대가_함께_보내도_한_통씩만_간다() throws Exception {
        enqueue(IntStream.range(0, 100).mapToObj(i -> "many" + i + "@example.com").toArray(String[]::new));
        try (var pool = Executors.newFixedThreadPool(4)) {
            Callable<Object> server = Executors.callable(this::sendDue);
            for (var done : pool.invokeAll(List.of(server, server, server, server))) {
                done.get();
            }
        }
        assertThat(received()).hasSize(100)
                .extracting(m -> m.at("/To/0/Address").asString()).doesNotHaveDuplicates();
    }

    @Test
    void 관리자가_실패한_메일을_보고_다시_보낸다() throws Exception {
        enqueue("one@example.com", "two@example.com", "three@example.com");
        rejectRecipients(550);
        sendDue();
        acceptRecipients();

        String email = member();
        mvc.perform(get(URL).with(user(memberService.loadUserByUsername(email)))).andExpect(status().isForbidden());
        var admin = user("admin").roles("ADMIN");
        mvc.perform(get(URL).param("status", "FAILED").with(admin))
                .andExpect(jsonPath("$.totalItems").value(3))
                .andExpect(jsonPath("$.items[0].recipient").value("three@example.com"))
                .andExpect(jsonPath("$.items[0].lastError").isNotEmpty());
        mvc.perform(get(URL).param("status", "SENT").with(admin)).andExpect(jsonPath("$.totalItems").value(0));

        long id = mails().getFirst().id();
        mvc.perform(post(URL + "/" + id + "/retry").with(admin).with(csrf())).andExpect(status().isNoContent());
        sendDue();
        assertThat(received()).hasSize(1);
        // 이미 보낸 메일은 다시 보낼 수 없습니다.
        mvc.perform(post(URL + "/" + id + "/retry").with(admin).with(csrf())).andExpect(status().isConflict());

        mvc.perform(post(URL + "/retry").with(admin).with(csrf())).andExpect(status().isNoContent());
        sendDue();
        assertThat(received()).hasSize(3);
    }

    @Test
    void 끝난_메일은_30일_뒤에_지운다() {
        enqueue("sent@example.com");
        sendDue();
        enqueue("waiting@example.com");
        jdbcClient.sql("update mail_message set created_at = utc_timestamp(6) - interval 31 day").update();
        enqueue("new@example.com");
        sendDue();
        jdbcClient.sql("update mail_message set status = 'PENDING' where recipient = 'waiting@example.com'").update();
        outbox.deleteOld();
        assertThat(mails()).extracting(MailResponse::recipient)
                .containsExactlyInAnyOrder("waiting@example.com", "new@example.com");
    }

    @Test
    void 메일은_업무_트랜잭션_안에서만_저장한다() {
        assertThatThrownBy(() -> outbox.enqueue(List.of("a@example.com"), "제목", "본문"))
                .isInstanceOf(IllegalTransactionStateException.class);
    }

    private void enqueue(String... recipients) {
        transaction.executeWithoutResult(tx -> outbox.enqueue(List.of(recipients), "제목", "본문"));
    }

    private Claimed claim() {
        return outbox.claim().orElseThrow();
    }

    private void sendDue() {
        dispatcher.sendDue();
    }

    /** 다음에 보낼 시각까지 기다린 것으로 합니다. */
    private void makeDue() {
        jdbcClient.sql("update mail_message set next_attempt_at = utc_timestamp(6)").update();
    }

    private List<MailResponse> mails() {
        return outbox.list(null, 0).items();
    }

    private MailResponse only() {
        assertThat(mails()).hasSize(1);
        return mails().getFirst();
    }

    private List<JsonNode> received() {
        return mailpitApi.get().uri("/messages?limit=500").retrieve().body(JsonNode.class)
                .get("messages").valueStream().toList();
    }

    private void rejectRecipients(int code) {
        setChaos(code, 100);
    }

    private void acceptRecipients() {
        setChaos(451, 0);
    }

    private void setChaos(int code, int probability) {
        mailpitApi.put().uri("/chaos").contentType(MediaType.APPLICATION_JSON)
                .body("{\"Recipient\":{\"ErrorCode\":%d,\"Probability\":%d}}".formatted(code, probability))
                .retrieve().toBodilessEntity();
    }

    private void request(String email, Long optionId) {
        alertService.request(memberService.loadUserByUsername(email).getId(), optionId);
    }

    private Long soldOutOption(String name) {
        Long productId = productService.create(new ProductForm("소금창고", name + "-" + UUID.randomUUID(),
                SubCategory.TSHIRT, "설명", 10000, 0, "#000000"), List.of(new NewOption("M", 0)));
        return productService.get(productId).options().getFirst().id();
    }

    private String member() {
        String email = UUID.randomUUID() + "@example.com";
        memberService.signUp(email, "test-pass-1", "테스터");
        jdbcClient.sql("update member set email_verified_at = utc_timestamp(6) where email = :email")
                .param("email", email).update();
        return email;
    }
}
