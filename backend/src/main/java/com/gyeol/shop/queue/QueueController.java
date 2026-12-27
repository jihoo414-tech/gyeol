package com.gyeol.shop.queue;

import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.queue.QueueService.QueueResponse;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/queue/{productId}")
@RequiredArgsConstructor
public class QueueController {

    private final QueueService queueService;

    /** 여러 번 불러도 처음 선 자리를 지킵니다. */
    @PostMapping
    public QueueResponse join(@AuthenticationPrincipal LoginMember member, @PathVariable Long productId) {
        return queueService.join(member.getId(), productId);
    }

    /** 순서를 확인하고, 차례가 되면 입장합니다. 줄에 남아 있으려면 주기적으로 불러야 합니다. */
    @GetMapping("/tickets/{ticket}")
    public QueueResponse check(@PathVariable Long productId, @PathVariable String ticket) {
        return queueService.check(productId, ticket);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void leave(@AuthenticationPrincipal LoginMember member, @PathVariable Long productId) {
        queueService.leave(member.getId(), List.of(productId));
    }
}
