package com.gyeol.shop.point;

import com.gyeol.shop.member.LoginMember;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/points")
@RequiredArgsConstructor
public class PointController {

    private final PointService pointService;

    @GetMapping
    public PointService.PointResponse get(@AuthenticationPrincipal LoginMember member,
                                          @RequestParam(defaultValue = "0") int page) {
        return pointService.get(member.getId(), page);
    }
}
