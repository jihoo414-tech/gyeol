package com.gyeol.shop.order;

import com.gyeol.shop.common.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** /api/admin 아래는 SecurityConfig에서 관리자만 허용합니다. */
@RestController
@RequestMapping("/api/admin/returns")
@RequiredArgsConstructor
public class AdminReturnController {

    private final ReturnService returnService;

    public record RejectRequest(
            @NotBlank(message = "거절 사유를 입력해 주세요.")
            @Size(max = 200, message = "거절 사유는 200자 이하로 입력해 주세요.") String reason) {
    }

    @GetMapping
    public PageResponse<ReturnService.AdminReturnResponse> list(@RequestParam(required = false) ReturnStatus status,
                                                                @RequestParam(defaultValue = "0") int page) {
        return returnService.list(null, status, page);
    }

    @PostMapping("/{id}/complete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void complete(@PathVariable Long id) {
        returnService.complete(id);
    }

    @PostMapping("/{id}/reject")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reject(@PathVariable Long id, @Valid @RequestBody RejectRequest request) {
        returnService.reject(id, request.reason());
    }
}
