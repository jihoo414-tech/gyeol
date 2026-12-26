package com.gyeol.shop.question;

import com.gyeol.shop.common.PageResponse;
import com.gyeol.shop.member.LoginMember;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class QuestionController {

    private final QuestionService questionService;

    public record AskRequest(
            @NotNull(message = "상품을 선택해 주세요.") Long productId,
            @NotBlank(message = "문의 내용을 입력해 주세요.")
            @Size(max = 1000, message = "문의는 1000자 이하로 입력해 주세요.") String content,
            boolean secret) {
    }

    public record QuestionCreated(Long id) {
    }

    /** 로그인하지 않아도 볼 수 있습니다. 그때 member는 null입니다. */
    @GetMapping("/products/{productId}/questions")
    public PageResponse<QuestionService.QuestionResponse> list(@AuthenticationPrincipal LoginMember member,
                                                               @PathVariable Long productId,
                                                               @RequestParam(defaultValue = "0") int page) {
        return questionService.list(productId, member, page);
    }

    @GetMapping("/questions/mine")
    public PageResponse<QuestionService.ProductQuestion> mine(@AuthenticationPrincipal LoginMember member,
                                                              @RequestParam(defaultValue = "0") int page) {
        return questionService.mine(member, page);
    }

    @PostMapping("/questions")
    @ResponseStatus(HttpStatus.CREATED)
    public QuestionCreated ask(@AuthenticationPrincipal LoginMember member, @Valid @RequestBody AskRequest request) {
        return new QuestionCreated(questionService.ask(member.getId(), request.productId(),
                request.content(), request.secret()));
    }

    @DeleteMapping("/questions/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal LoginMember member, @PathVariable Long id) {
        questionService.delete(member.getId(), id);
    }
}
