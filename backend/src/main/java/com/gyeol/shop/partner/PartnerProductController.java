package com.gyeol.shop.partner;

import com.gyeol.shop.common.PageResponse;
import com.gyeol.shop.member.LoginMember;
import com.gyeol.shop.product.AdminProductController.CreateRequest;
import com.gyeol.shop.product.AdminProductController.ImageAdded;
import com.gyeol.shop.product.AdminProductController.OnSaleRequest;
import com.gyeol.shop.product.AdminProductController.OptionRequest;
import com.gyeol.shop.product.AdminProductController.ProductCreated;
import com.gyeol.shop.product.AdminProductController.ProductInfo;
import com.gyeol.shop.product.AdminProductController.ReleaseRequest;
import com.gyeol.shop.product.AdminProductController.StockRequest;
import com.gyeol.shop.product.AdminProductController.StockResponse;
import com.gyeol.shop.product.AdminProductService;
import com.gyeol.shop.product.ProductApproval;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * 관리자의 상품 관리(AdminProductController)와 같은 주소와 형식을 쓰되, 자기 브랜드의 상품만 다룹니다.
 * 상품이나 옵션 번호를 받는 요청은 모두 자기 브랜드인지 먼저 확인해야 합니다.
 */
@RestController
@RequestMapping("/api/partner")
@RequiredArgsConstructor
public class PartnerProductController {

    private final PartnerService partnerService;
    private final AdminProductService productService;

    @GetMapping("/products")
    public PageResponse<AdminProductService.AdminProduct> list(@AuthenticationPrincipal LoginMember member,
                                                               @RequestParam(defaultValue = "") String q,
                                                               @RequestParam(required = false) ProductApproval approval,
                                                               @RequestParam(defaultValue = "0") int page) {
        return productService.list(partnerService.requireBrand(member.getId()).id(), q, approval, page);
    }

    @GetMapping("/products/{id}")
    public AdminProductService.AdminProductDetail get(@AuthenticationPrincipal LoginMember member,
                                                      @PathVariable Long id) {
        requireOwn(member, id);
        return productService.get(id);
    }

    @PostMapping("/products")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductCreated create(@AuthenticationPrincipal LoginMember member,
                                 @Valid @RequestBody CreateRequest request) {
        String brand = partnerService.requireBrand(member.getId()).name();
        return new ProductCreated(productService.createForApproval(request.product().toForm(brand), request.newOptions(),
                request.newRelease()));
    }

    @PutMapping("/products/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void edit(@AuthenticationPrincipal LoginMember member, @PathVariable Long id,
                     @Valid @RequestBody ProductInfo request) {
        String brand = requireOwn(member, id);
        productService.edit(id, request.toForm(brand));
    }

    @PutMapping("/products/{id}/on-sale")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeOnSale(@AuthenticationPrincipal LoginMember member, @PathVariable Long id,
                             @Valid @RequestBody OnSaleRequest request) {
        requireOwn(member, id);
        productService.changeOnSale(id, request.onSale());
    }

    @PostMapping("/products/{id}/request-approval")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void requestApproval(@AuthenticationPrincipal LoginMember member, @PathVariable Long id) {
        requireOwn(member, id);
        productService.requestApproval(id);
    }

    @PutMapping("/products/{id}/release")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeRelease(@AuthenticationPrincipal LoginMember member, @PathVariable Long id,
                              @Valid @RequestBody ReleaseRequest request) {
        requireOwn(member, id);
        productService.changeRelease(id, request.toRelease());
    }

    @DeleteMapping("/products/{id}/release")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeRelease(@AuthenticationPrincipal LoginMember member, @PathVariable Long id) {
        requireOwn(member, id);
        productService.changeRelease(id, null);
    }

    @PostMapping("/products/{id}/options")
    @ResponseStatus(HttpStatus.CREATED)
    public void addOption(@AuthenticationPrincipal LoginMember member, @PathVariable Long id,
                          @Valid @RequestBody OptionRequest request) {
        requireOwn(member, id);
        productService.addOption(id, request.size(), request.stock());
    }

    @PostMapping("/products/{id}/images")
    @ResponseStatus(HttpStatus.CREATED)
    public ImageAdded addImage(@AuthenticationPrincipal LoginMember member, @PathVariable Long id,
                               @RequestParam MultipartFile file) {
        requireOwn(member, id);
        return new ImageAdded(productService.addImage(id, file));
    }

    @PutMapping("/products/{id}/images/{imageId}/main")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void makeMainImage(@AuthenticationPrincipal LoginMember member, @PathVariable Long id,
                              @PathVariable String imageId) {
        requireOwn(member, id);
        productService.makeMainImage(id, imageId);
    }

    @DeleteMapping("/products/{id}/images/{imageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeImage(@AuthenticationPrincipal LoginMember member, @PathVariable Long id,
                            @PathVariable String imageId) {
        requireOwn(member, id);
        productService.removeImage(id, imageId);
    }

    @PostMapping("/options/{id}/stock")
    public StockResponse adjustStock(@AuthenticationPrincipal LoginMember member, @PathVariable Long id,
                                     @Valid @RequestBody StockRequest request) {
        productService.requireOptionBrand(id, partnerService.requireBrand(member.getId()).id());
        return new StockResponse(productService.adjustStock(id, request.change()));
    }

    /** 자기 브랜드의 이름을 돌려줍니다. */
    private String requireOwn(LoginMember member, Long productId) {
        var brand = partnerService.requireBrand(member.getId());
        productService.requireBrand(productId, brand.id());
        return brand.name();
    }
}
