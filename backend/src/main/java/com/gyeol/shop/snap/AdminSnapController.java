package com.gyeol.shop.snap;

import com.gyeol.shop.common.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** /api/admin 아래는 SecurityConfig에서 관리자만 허용합니다. */
@RestController
@RequestMapping("/api/admin/snaps")
@RequiredArgsConstructor
public class AdminSnapController {

    private final SnapService snapService;

    public record ReviewRequest(@NotNull(message = "숨길지 정해 주세요.") Boolean hidden) {
    }

    @GetMapping
    public PageResponse<SnapService.AdminSnap> list(@RequestParam(required = false) SnapStatus status,
                                                    @RequestParam(defaultValue = "0") int page) {
        return snapService.listAll(status, page);
    }

    @PutMapping("/{id}/hidden")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void review(@PathVariable Long id, @Valid @RequestBody ReviewRequest request) {
        snapService.review(id, request.hidden());
    }
}
