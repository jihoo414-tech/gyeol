package com.gyeol.shop.grade;

import com.gyeol.shop.member.LoginMember;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/grade")
@RequiredArgsConstructor
public class GradeController {

    private final GradeService gradeService;

    @GetMapping
    public GradeService.GradeResponse mine(@AuthenticationPrincipal LoginMember member) {
        return gradeService.get(member.getId());
    }
}
