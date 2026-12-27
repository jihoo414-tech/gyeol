package com.gyeol.shop.mail;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.common.PageResponse;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 보낼 메일을 저장해 두는 곳입니다. 실제로 보내는 일은 MailDispatcher가 합니다.
 * 서버가 여러 대일 때 시계가 달라도 되도록 시각은 모두 DB의 시계로 정합니다.
 */
@Service
@RequiredArgsConstructor
public class MailOutbox {

    /** 실패할 때마다 다음 시도까지 기다리는 시간. 모두 실패하면 처음 시도부터 약 8시간 30분 뒤에 포기합니다. */
    static final List<Duration> RETRY_DELAYS = List.of(Duration.ofMinutes(1), Duration.ofMinutes(5),
            Duration.ofMinutes(30), Duration.ofHours(2), Duration.ofHours(6));
    static final int MAX_ATTEMPTS = RETRY_DELAYS.size() + 1;
    /** 보내다가 서버가 꺼지면 이 시간이 지난 뒤 다시 보냅니다. 메일 하나를 보내는 제한 시간보다 충분히 길어야 합니다. */
    static final Duration LEASE = Duration.ofMinutes(5);
    static final int KEEP_DAYS = 30;

    private static final int INSERT_SIZE = 500;
    private static final int PAGE_SIZE = 20;

    private final JdbcClient jdbcClient;
    private final MailSettings settings;

    /** attempts는 이번 시도까지 센 횟수입니다. */
    record Claimed(long id, String recipient, String subject, String body, int attempts) {
    }

    private record Due(long id, String recipient, String subject, String body, int attempts, boolean expired) {
    }

    /** nextAttemptAt은 기다리는 중일 때만 있습니다. */
    public record MailResponse(long id, String recipient, String subject, MailStatus status, int attempts,
                               Instant nextAttemptAt, String lastError, Instant createdAt, Instant sentAt) {
    }

    /** 메일을 쓰지 않는 서버에서는 false입니다. 그때는 받는 사람을 찾을 필요도 없습니다. */
    public boolean isEnabled() {
        return settings.enabled;
    }

    /** 메일에 넣을 화면 주소 */
    public String link(String path) {
        return settings.siteUrl + path;
    }

    /**
     * 같은 내용을 여러 사람에게 한 통씩 보내도록 저장합니다. 부르는 쪽 트랜잭션에 묶여, 취소되면 메일도 나가지 않습니다.
     * 부르는 쪽이 재고 행을 잠그고 있으므로 받는 사람이 많아도 빨리 끝나게 여러 줄씩 넣습니다.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(List<String> recipients, String subject, String body) {
        enqueue(recipients, subject, body, null);
    }

    /** 인증번호처럼 validFor가 지나면 쓸모없는 메일. 그때까지 못 보내면 보내지 않고, 보낸 뒤에는 본문을 지웁니다. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void enqueue(List<String> recipients, String subject, String body, Duration validFor) {
        if (!settings.enabled) {
            return;
        }
        // 제목에 줄바꿈이 있으면 메일 헤더가 깨집니다.
        String oneLine = subject.replaceAll("\\R", " ");
        for (int from = 0; from < recipients.size(); from += INSERT_SIZE) {
            var chunk = recipients.subList(from, Math.min(from + INSERT_SIZE, recipients.size()));
            var insert = jdbcClient.sql("""
                    insert into mail_message (recipient, subject, body, status, attempts, next_attempt_at, created_at,
                                              expires_at)
                    values\s""" + IntStream.range(0, chunk.size())
                    .mapToObj(i -> "(:r" + i + ", :subject, :body, 'PENDING', 0, utc_timestamp(6), utc_timestamp(6),"
                            + " utc_timestamp(6) + interval :seconds second)")
                    .collect(Collectors.joining(", ")))
                    .param("subject", oneLine).param("body", body)
                    .param("seconds", validFor == null ? null : validFor.toSeconds());
            for (int i = 0; i < chunk.size(); i++) {
                insert = insert.param("r" + i, chunk.get(i));
            }
            insert.update();
        }
    }

    /**
     * 보낼 때가 된 메일 하나를 집습니다. 다른 서버가 집는 중인 행은 건너뛰고, 메일을 보내는 동안에는 행을 잠그지 않습니다.
     * 시도 횟수를 보내기 전에 세므로, 보내다가 서버가 꺼지는 일이 되풀이되어도 언젠가 멈춥니다.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    Optional<Claimed> claim() {
        while (true) {
            var due = jdbcClient.sql("""
                    select id, recipient, subject, body, attempts,
                        coalesce(expires_at <= utc_timestamp(6), false) expired from mail_message
                    where status = 'PENDING' and next_attempt_at <= utc_timestamp(6)
                    order by next_attempt_at limit 1 for update skip locked""").query(Due.class).optional();
            if (due.isEmpty()) {
                return Optional.empty();
            }
            Due mail = due.get();
            if (!mail.expired() && mail.attempts() < MAX_ATTEMPTS) {
                jdbcClient.sql("""
                                update mail_message set attempts = attempts + 1,
                                    next_attempt_at = utc_timestamp(6) + interval :seconds second
                                where id = :id""")
                        .param("seconds", LEASE.toSeconds()).param("id", mail.id()).update();
                return Optional.of(new Claimed(mail.id(), mail.recipient(), mail.subject(), mail.body(),
                        mail.attempts() + 1));
            }
            jdbcClient.sql("""
                            update mail_message set status = 'FAILED', last_error = :error,
                                body = if(expires_at is null, body, '')
                            where id = :id""")
                    .param("error", mail.expired() ? "쓸 수 있는 시간이 지나 보내지 않았습니다."
                            : "보내는 중에 서버가 꺼져 결과를 알 수 없습니다.").param("id", mail.id()).update();
        }
    }

    @Transactional
    void markSent(Claimed mail) {
        jdbcClient.sql("""
                        update mail_message set status = 'SENT', sent_at = utc_timestamp(6), last_error = null,
                            body = if(expires_at is null, body, '')
                        where id = :id and status = 'PENDING' and attempts = :attempts""")
                .param("id", mail.id()).param("attempts", mail.attempts()).update();
    }

    /** 다시 보낼 시각을 정합니다. 다시 보내도 소용없거나 횟수를 다 썼으면 실패로 끝냅니다. */
    @Transactional
    void markFailed(Claimed mail, String error, boolean retryable) {
        boolean retry = retryable && mail.attempts() < MAX_ATTEMPTS;
        // 그사이 다른 서버가 다시 집었으면 횟수가 달라져 아무것도 바꾸지 않습니다.
        jdbcClient.sql("""
                        update mail_message set status = :status, last_error = :error,
                            next_attempt_at = utc_timestamp(6) + interval :seconds second
                        where id = :id and status = 'PENDING' and attempts = :attempts""")
                .param("status", (retry ? MailStatus.PENDING : MailStatus.FAILED).name())
                .param("error", error.substring(0, Math.min(error.length(), 500)))
                .param("seconds", retry ? RETRY_DELAYS.get(mail.attempts() - 1).toSeconds() : 0)
                .param("id", mail.id()).param("attempts", mail.attempts()).update();
    }

    /** status가 null이면 모두 보여 줍니다. */
    @Transactional(readOnly = true)
    public PageResponse<MailResponse> list(MailStatus status, int page) {
        if (page < 0) {
            throw ApiException.badRequest("페이지 정보가 올바르지 않습니다.");
        }
        String where = status == null ? "" : " where status = :status";
        String name = status == null ? "" : status.name();
        long total = jdbcClient.sql("select count(*) from mail_message" + where)
                .param("status", name).query(Long.class).single();
        var items = jdbcClient.sql("select * from mail_message" + where + " order by id desc limit :size offset :offset")
                .param("status", name).param("size", PAGE_SIZE).param("offset", (long) page * PAGE_SIZE)
                .query(MailOutbox::response).list();
        return new PageResponse<>(items, page, Math.toIntExact((total + PAGE_SIZE - 1) / PAGE_SIZE), total);
    }

    /** 실패한 메일을 처음부터 다시 시도합니다. id가 null이면 실패한 메일 모두입니다. */
    @Transactional
    public int retry(Long id) {
        int count = jdbcClient.sql("""
                        update mail_message set status = 'PENDING', attempts = 0, next_attempt_at = utc_timestamp(6)
                        where status = 'FAILED'""" + (id == null ? "" : " and id = :id"))
                .param("id", id).update();
        if (id != null && count == 0) {
            throw ApiException.conflict("실패한 메일만 다시 보낼 수 있습니다. 새로고침해 주세요.");
        }
        return count;
    }

    /** 회원의 이메일이 들어 있으므로 끝난 메일은 오래 두지 않습니다. */
    @Scheduled(fixedDelay = 1, timeUnit = TimeUnit.DAYS)
    void deleteOld() {
        jdbcClient.sql("""
                        delete from mail_message
                        where status <> 'PENDING' and created_at < utc_timestamp(6) - interval :days day""")
                .param("days", KEEP_DAYS).update();
    }

    private static MailResponse response(ResultSet rs, int row) throws SQLException {
        var status = MailStatus.valueOf(rs.getString("status"));
        return new MailResponse(rs.getLong("id"), rs.getString("recipient"), rs.getString("subject"), status,
                rs.getInt("attempts"), status == MailStatus.PENDING ? instant(rs, "next_attempt_at") : null,
                rs.getString("last_error"), instant(rs, "created_at"), instant(rs, "sent_at"));
    }

    /** DB에는 시각을 UTC로 저장합니다. */
    private static Instant instant(ResultSet rs, String column) throws SQLException {
        var time = rs.getObject(column, LocalDateTime.class);
        return time == null ? null : time.toInstant(ZoneOffset.UTC);
    }
}
