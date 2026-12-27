package com.gyeol.shop.mail;

import com.gyeol.shop.mail.MailOutbox.Claimed;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.AddressException;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.eclipse.angus.mail.smtp.SMTPAddressFailedException;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 저장된 메일을 보냅니다. 보낸 직후 결과를 저장하기 전에 서버가 꺼지면 같은 메일이 한 번 더 갈 수 있습니다.
 * 메일 서버와 DB를 한 번에 확정할 방법이 없어, 빠지는 것보다 겹치는 쪽을 골랐습니다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class MailDispatcher {

    private final MailOutbox outbox;
    private final MailSettings settings;
    private final JavaMailSender mailSender;

    @Scheduled(fixedDelayString = "${app.mail.poll-interval}")
    void sendDue() {
        if (!settings.enabled) {
            return;
        }
        for (var mail = outbox.claim(); mail.isPresent(); mail = outbox.claim()) {
            if (!send(mail.get())) {
                return;
            }
        }
    }

    /** 메일 서버에 연결하지 못했으면 false. 나머지 메일의 시도 횟수를 헛되이 쓰지 않도록 이번 차례를 멈춥니다. */
    private boolean send(Claimed mail) {
        try {
            var message = mailSender.createMimeMessage();
            var helper = new MimeMessageHelper(message, StandardCharsets.UTF_8.name());
            helper.setFrom(settings.from);
            helper.setTo(mail.recipient());
            helper.setSubject(mail.subject());
            helper.setText(mail.body());
            // 다시 보내도 같은 번호라서, 겹쳐 온 메일을 알아볼 수 있습니다.
            message.setHeader("Message-ID", "<mail-" + mail.id() + "@" + settings.from.replaceAll(".*@|>.*", "") + ">");
            mailSender.send(message);
        } catch (MessagingException | MailException e) {
            // 연결한 뒤에 이 메일만 실패하면 Spring이 원인(cause) 없이 메일별 예외만 담아 줍니다.
            boolean onlyThisMail = e instanceof MessagingException || e instanceof MailSendException && e.getCause() == null;
            Exception cause = e instanceof MailSendException sent && sent.getMessageExceptions().length > 0
                    ? sent.getMessageExceptions()[0] : e;
            outbox.markFailed(mail, describe(cause), !isBadRecipient(cause));
            // 받는 사람의 주소는 로그에 남기지 않습니다. 메일 서버의 답에도 주소가 들어 있을 수 있습니다.
            log.warn("메일 {}번을 보내지 못했습니다. {}번째 시도, {}", mail.id(), mail.attempts(), cause.getClass().getSimpleName());
            return onlyThisMail;
        }
        outbox.markSent(mail);
        return true;
    }

    /**
     * 없는 주소처럼 다시 보내도 소용없는 경우. 받는 사람을 5xx로 거절한 것만 봅니다.
     * 보내는 주소나 계정 문제도 5xx로 오지만, 설정을 고치면 갈 메일이라 다시 시도합니다.
     */
    private static boolean isBadRecipient(Exception e) {
        for (Exception next = e; next != null;
                next = next instanceof MessagingException m ? m.getNextException() : null) {
            if (next instanceof AddressException
                    || next instanceof SMTPAddressFailedException failed && failed.getReturnCode() >= 500) {
                return true;
            }
        }
        return false;
    }

    /** 바깥 예외는 "Invalid Addresses"처럼 뭉뚱그린 글이라 메일 서버의 답이 든 안쪽 것을 씁니다. */
    private static String describe(Exception e) {
        Throwable inner = e;
        while (true) {
            Throwable next = inner instanceof MessagingException m ? m.getNextException() : inner.getCause();
            if (next == null) {
                return inner.getMessage() == null ? inner.toString() : inner.getMessage().strip();
            }
            inner = next;
        }
    }
}
