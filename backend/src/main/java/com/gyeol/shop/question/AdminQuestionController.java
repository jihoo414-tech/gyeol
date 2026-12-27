package com.gyeol.shop.question;

import com.gyeol.shop.common.PageResponse;
import com.gyeol.shop.member.LoginMember;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** /api/admin 아래는 SecurityConfig에서 관리자만 허용합니다. */
@RestController
@RequestMapping("/api/admin/questions")
@RequiredArgsConstructor
public class AdminQuestionController {

    private final QuestionService questionService;

    public record AnswerRequest(
            @NotBlank(message = "답변을 입력해 주세요.")
            @Size(max = 1000, message = "답변은 1000자 이하로 입력해 주세요.") String answer) {
    }

    @GetMapping
    public PageResponse<QuestionService.ProductQuestion> list(@AuthenticationPrincipal LoginMember admin,
                                                              @RequestParam(required = false) Boolean answered,
                                                              @RequestParam(defaultValue = "0") int page) {
        return questionService.listAll(admin, null, answered, page);
    }

    @PutMapping("/{id}/answer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void answer(@PathVariable Long id, @Valid @RequestBody AnswerRequest request) {
        questionService.answer(id, request.answer());
    }
}
