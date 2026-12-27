package com.gyeol.shop.mail;

import com.gyeol.shop.common.PageResponse;
import com.gyeol.shop.mail.MailOutbox.MailResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** /api/admin 아래는 SecurityConfig에서 관리자만 허용합니다. */
@RestController
@RequestMapping("/api/admin/mails")
@RequiredArgsConstructor
public class AdminMailController {

    private final MailOutbox outbox;

    @GetMapping
    public PageResponse<MailResponse> list(@RequestParam(required = false) MailStatus status,
                                           @RequestParam(defaultValue = "0") int page) {
        return outbox.list(status, page);
    }

    @PostMapping("/{id}/retry")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retry(@PathVariable Long id) {
        outbox.retry(id);
    }

    @PostMapping("/retry")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void retryAll() {
        outbox.retry(null);
    }
}
