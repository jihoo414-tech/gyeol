package com.gyeol.shop.partner;

import com.gyeol.shop.common.PageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** /api/admin 아래는 SecurityConfig에서 관리자만 허용합니다. */
@RestController
@RequestMapping("/api/admin/brands")
@RequiredArgsConstructor
public class AdminBrandController {

    private final PartnerService partnerService;

    public record BrandRequest(
            @NotBlank(message = "브랜드 이름을 입력해 주세요.")
            @Size(max = 50, message = "브랜드 이름은 50자 이하로 입력해 주세요.") String name) {
    }

    public record CommissionRateRequest(
            @NotNull(message = "수수료율을 입력해 주세요.")
            @Min(value = 0, message = "수수료율은 0% 이상이어야 합니다.")
            @Max(value = 100, message = "수수료율은 100% 이하여야 합니다.") Integer commissionRate) {
    }

    public record BrandCreated(Long id) {
    }

    @GetMapping
    public PageResponse<PartnerService.BrandPartners> list(@RequestParam(defaultValue = "") String q,
                                                           @RequestParam(defaultValue = "0") int page) {
        return partnerService.list(q, page);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BrandCreated add(@Valid @RequestBody BrandRequest request) {
        return new BrandCreated(partnerService.addBrand(request.name()));
    }

    @PutMapping("/{id}/commission-rate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeCommissionRate(@PathVariable Long id, @Valid @RequestBody CommissionRateRequest request) {
        partnerService.changeCommissionRate(id, request.commissionRate());
    }

    @PostMapping("/{id}/invite")
    @ResponseStatus(HttpStatus.CREATED)
    public PartnerService.Invite invite(@PathVariable Long id) {
        return partnerService.invite(id);
    }

    @DeleteMapping("/{id}/managers/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeManager(@PathVariable Long id, @PathVariable Long memberId) {
        partnerService.removeManager(id, memberId);
    }
}
