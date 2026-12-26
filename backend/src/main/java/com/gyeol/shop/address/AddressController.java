package com.gyeol.shop.address;

import com.gyeol.shop.member.LoginMember;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/addresses")
@RequiredArgsConstructor
public class AddressController {

    private final AddressService addressService;

    /** 저장한 배송지로 바로 주문할 수 있게 OrderRequest와 같은 규칙으로 확인합니다. */
    public record AddressRequest(
            @NotBlank(message = "받는 분을 입력해 주세요.")
            @Size(max = 30, message = "받는 분은 30자 이하로 입력해 주세요.") String receiverName,
            @NotNull(message = "연락처를 입력해 주세요.")
            @Pattern(regexp = "0\\d{1,2}-?\\d{3,4}-?\\d{4}", message = "연락처 형식이 올바르지 않습니다.") String phone,
            @NotBlank(message = "주소를 입력해 주세요.")
            @Size(max = 200, message = "주소는 200자 이하로 입력해 주세요.") String address) {
    }

    public record AddressCreated(Long id) {
    }

    @GetMapping
    public List<AddressService.AddressResponse> list(@AuthenticationPrincipal LoginMember member) {
        return addressService.list(member.getId());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AddressCreated add(@AuthenticationPrincipal LoginMember member, @Valid @RequestBody AddressRequest request) {
        return new AddressCreated(addressService.add(member.getId(),
                request.receiverName(), request.phone(), request.address()));
    }

    @PutMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void edit(@AuthenticationPrincipal LoginMember member, @PathVariable Long id,
                     @Valid @RequestBody AddressRequest request) {
        addressService.edit(member.getId(), id, request.receiverName(), request.phone(), request.address());
    }

    @PutMapping("/{id}/default")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void makeDefault(@AuthenticationPrincipal LoginMember member, @PathVariable Long id) {
        addressService.makeDefault(member.getId(), id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal LoginMember member, @PathVariable Long id) {
        addressService.delete(member.getId(), id);
    }
}
