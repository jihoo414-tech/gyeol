package com.gyeol.shop.snap;

import com.gyeol.shop.common.PageResponse;
import com.gyeol.shop.member.LoginMember;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/snaps")
@RequiredArgsConstructor
public class SnapController {

    private final SnapService snapService;

    public record SnapCreated(Long id) {
    }

    public record ReportRequest(@NotNull(message = "신고 이유를 골라 주세요.") ReportReason reason) {
    }

    /** 로그인하지 않아도 볼 수 있습니다. */
    @GetMapping
    public PageResponse<SnapService.SnapSummary> list(@RequestParam(required = false) Long productId,
                                                      @RequestParam(defaultValue = "NEWEST") SnapSort sort,
                                                      @RequestParam(defaultValue = "0") int page) {
        return snapService.list(productId, sort, page);
    }

    @GetMapping("/mine")
    public PageResponse<SnapService.SnapSummary> mine(@AuthenticationPrincipal LoginMember member,
                                                      @RequestParam(defaultValue = "0") int page) {
        return snapService.mine(member.getId(), page);
    }

    /** 로그인하지 않아도 볼 수 있습니다. 그때 member는 null입니다. */
    @GetMapping("/{id}")
    public SnapService.SnapDetail detail(@AuthenticationPrincipal LoginMember member, @PathVariable Long id) {
        return snapService.detail(id, member);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SnapCreated upload(@AuthenticationPrincipal LoginMember member, @RequestParam MultipartFile file,
                              @RequestParam(defaultValue = "") String content,
                              @RequestParam(defaultValue = "") List<Long> productIds) {
        return new SnapCreated(snapService.upload(member.getId(), file, content, productIds));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal LoginMember member, @PathVariable Long id) {
        snapService.delete(member.getId(), id);
    }

    @PutMapping("/{id}/like")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void like(@AuthenticationPrincipal LoginMember member, @PathVariable Long id) {
        snapService.like(member, id);
    }

    @DeleteMapping("/{id}/like")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlike(@AuthenticationPrincipal LoginMember member, @PathVariable Long id) {
        snapService.unlike(member.getId(), id);
    }

    @PostMapping("/{id}/reports")
    @ResponseStatus(HttpStatus.CREATED)
    public void report(@AuthenticationPrincipal LoginMember member, @PathVariable Long id,
                       @Valid @RequestBody ReportRequest request) {
        snapService.report(member, id, request.reason());
    }
}
