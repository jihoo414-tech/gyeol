package com.gyeol.shop.mail;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 메일 서버(MAIL_HOST)를 넣지 않으면 메일을 만들지도 보내지도 않습니다. */
@Component
class MailSettings {

    final boolean enabled;
    final String from;
    final String siteUrl;

    MailSettings(@Value("${spring.mail.host:}") String host, @Value("${app.mail.from:}") String from,
                 @Value("${app.mail.site-url:}") String siteUrl) {
        enabled = !host.isBlank();
        this.from = from.strip();
        this.siteUrl = siteUrl.strip().replaceAll("/+$", "");
        if (enabled && (this.from.isEmpty() || this.siteUrl.isEmpty())) {
            throw new IllegalStateException("메일을 보내려면 MAIL_FROM과 SITE_URL도 넣어야 합니다.");
        }
    }
}
