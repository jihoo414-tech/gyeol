package com.gyeol.shop.partner;

import com.gyeol.shop.common.PageResponse;
import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.question.AdminQuestionController.AnswerRequest;
import com.gyeol.shop.question.QuestionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** 자기 브랜드 상품의 문의만 보고 답합니다. */
@RestController
@RequestMapping("/api/partner/questions")
@RequiredArgsConstructor
public class PartnerQuestionController {

    private final PartnerService partnerService;
    private final QuestionService questionService;

    @GetMapping
    public PageResponse<QuestionService.ProductQuestion> list(@AuthenticationPrincipal LoginMember member,
                                                              @RequestParam(required = false) Boolean answered,
                                                              @RequestParam(defaultValue = "0") int page) {
        return questionService.listAll(member, brandId(member), answered, page);
    }

    @PutMapping("/{id}/answer")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void answer(@AuthenticationPrincipal LoginMember member, @PathVariable Long id,
                       @Valid @RequestBody AnswerRequest request) {
        questionService.requireBrand(id, brandId(member));
        questionService.answer(id, request.answer());
    }

    private Long brandId(LoginMember member) {
        return partnerService.requireBrand(member.getId()).id();
    }
}
