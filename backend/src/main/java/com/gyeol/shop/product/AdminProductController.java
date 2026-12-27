package com.gyeol.shop.product;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.common.PageResponse;
import com.gyeol.shop.product.AdminProductService.AdminProduct;
import com.gyeol.shop.product.AdminProductService.AdminProductDetail;
import com.gyeol.shop.product.AdminProductService.NewOption;
import com.gyeol.shop.product.AdminProductService.ProductForm;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** /api/admin 아래는 SecurityConfig에서 관리자만 허용합니다. */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminProductController {

    private static final int MAX_STOCK = 100_000;

    private final AdminProductService productService;

    public record ProductInfo(
            /* 브랜드 담당자는 보내지 않습니다. 보내도 쓰지 않고 자기 브랜드로 정합니다. */
            @Size(max = 50, message = "브랜드는 50자 이하로 입력해 주세요.") String brand,
            @NotBlank(message = "상품 이름을 입력해 주세요.")
            @Size(max = 100, message = "상품 이름은 100자 이하로 입력해 주세요.") String name,
            @NotNull(message = "분류를 선택해 주세요.") SubCategory subCategory,
            @NotBlank(message = "설명을 입력해 주세요.")
            @Size(max = 1000, message = "설명은 1000자 이하로 입력해 주세요.") String description,
            @Min(value = 10, message = "정가는 10원 이상이어야 합니다.")
            @Max(value = 100_000_000, message = "정가는 1억 원까지 입력할 수 있습니다.") int listPrice,
            @Min(value = 0, message = "할인율은 0~90%로 입력해 주세요.")
            @Max(value = 90, message = "할인율은 0~90%로 입력해 주세요.") int discountRate,
            @NotNull(message = "색상을 선택해 주세요.")
            @Pattern(regexp = "#[0-9a-fA-F]{6}", message = "색상 형식이 올바르지 않습니다.") String colorHex) {
        ProductForm toForm() {
            if (brand == null || brand.isBlank()) {
                throw ApiException.badRequest("브랜드를 입력해 주세요.");
            }
            return toForm(brand);
        }

        public ProductForm toForm(String brand) {
            return new ProductForm(brand, name, subCategory, description, listPrice, discountRate, colorHex);
        }
    }

    public record OptionRequest(
            @NotBlank(message = "사이즈를 입력해 주세요.")
            @Size(max = 20, message = "사이즈는 20자 이하로 입력해 주세요.") String size,
            @Min(value = 0, message = "재고는 0개 이상이어야 합니다.")
            @Max(value = MAX_STOCK, message = "재고는 10만 개까지 입력할 수 있습니다.") int stock) {
    }

    public record ReleaseRequest(
            @NotNull(message = "발매 시각을 입력해 주세요.") Instant opensAt,
            @NotNull(message = "1인당 구매 수량을 입력해 주세요.")
            @Min(value = 1, message = "1인당 구매 수량은 1개 이상이어야 합니다.")
            @Max(value = 99, message = "1인당 구매 수량은 99개까지 정할 수 있습니다.") Integer limitPerMember) {
        public LimitedRelease toRelease() {
            return new LimitedRelease(opensAt, limitPerMember);
        }
    }

    public record TimeSaleRequest(
            @NotNull(message = "타임세일 할인율을 입력해 주세요.")
            @Min(value = 1, message = "타임세일 할인율은 1~90%로 입력해 주세요.")
            @Max(value = 90, message = "타임세일 할인율은 1~90%로 입력해 주세요.") Integer discountRate,
            @NotNull(message = "시작 시각을 입력해 주세요.") Instant startsAt,
            @NotNull(message = "종료 시각을 입력해 주세요.") Instant endsAt) {
    }

    /** release를 보내지 않으면 일반 상품입니다. */
    public record CreateRequest(
            @NotNull(message = "상품 정보를 입력해 주세요.") @Valid ProductInfo product,
            @NotEmpty(message = "사이즈를 하나 이상 입력해 주세요.")
            @Size(max = 30, message = "사이즈는 30개까지 넣을 수 있습니다.") List<@NotNull @Valid OptionRequest> options,
            @Valid ReleaseRequest release) {
        public List<NewOption> newOptions() {
            return options.stream().map(o -> new NewOption(o.size(), o.stock())).toList();
        }

        /** 일반 상품이면 null입니다. */
        public LimitedRelease newRelease() {
            return release == null ? null : release.toRelease();
        }
    }

    public record OnSaleRequest(@NotNull(message = "판매 상태를 선택해 주세요.") Boolean onSale) {
    }

    public record RejectApprovalRequest(
            @NotBlank(message = "거절 사유를 입력해 주세요.")
            @Size(max = 200, message = "거절 사유는 200자 이하로 입력해 주세요.") String reason) {
    }

    public record StockRequest(
            @Min(value = -MAX_STOCK, message = "한 번에 10만 개까지 바꿀 수 있습니다.")
            @Max(value = MAX_STOCK, message = "한 번에 10만 개까지 바꿀 수 있습니다.") int change) {
    }

    public record ProductCreated(Long id) {
    }

    public record ImageAdded(String imageId) {
    }

    public record StockResponse(int stock) {
    }

    @GetMapping("/products")
    public PageResponse<AdminProduct> list(@RequestParam(defaultValue = "") String q,
                                           @RequestParam(required = false) ProductApproval approval,
                                           @RequestParam(defaultValue = "0") int page) {
        return productService.list(null, q, approval, page);
    }

    @GetMapping("/products/{id}")
    public AdminProductDetail get(@PathVariable Long id) {
        return productService.get(id);
    }

    @PostMapping("/products")
    @ResponseStatus(HttpStatus.CREATED)
    public ProductCreated create(@Valid @RequestBody CreateRequest request) {
        return new ProductCreated(productService.create(request.product().toForm(), request.newOptions(),
                request.newRelease()));
    }

    @PutMapping("/products/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void edit(@PathVariable Long id, @Valid @RequestBody ProductInfo request) {
        productService.edit(id, request.toForm());
    }

    @PutMapping("/products/{id}/on-sale")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeOnSale(@PathVariable Long id, @Valid @RequestBody OnSaleRequest request) {
        productService.changeOnSale(id, request.onSale());
    }

    @PostMapping("/products/{id}/approve")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void approve(@PathVariable Long id) {
        productService.approve(id);
    }

    @PostMapping("/products/{id}/reject")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reject(@PathVariable Long id, @Valid @RequestBody RejectApprovalRequest request) {
        productService.rejectApproval(id, request.reason());
    }

    @PutMapping("/products/{id}/release")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeRelease(@PathVariable Long id, @Valid @RequestBody ReleaseRequest request) {
        productService.changeRelease(id, request.toRelease());
    }

    @DeleteMapping("/products/{id}/release")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeRelease(@PathVariable Long id) {
        productService.changeRelease(id, null);
    }

    /** 타임세일은 관리자만 정합니다. 브랜드 담당자는 보기만 합니다. */
    @PutMapping("/products/{id}/time-sale")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changeTimeSale(@PathVariable Long id, @Valid @RequestBody TimeSaleRequest request) {
        productService.changeTimeSale(id, request.discountRate(), request.startsAt(), request.endsAt());
    }

    @DeleteMapping("/products/{id}/time-sale")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeTimeSale(@PathVariable Long id) {
        productService.removeTimeSale(id);
    }

    @PostMapping("/products/{id}/options")
    @ResponseStatus(HttpStatus.CREATED)
    public void addOption(@PathVariable Long id, @Valid @RequestBody OptionRequest request) {
        productService.addOption(id, request.size(), request.stock());
    }

    @PostMapping("/products/{id}/images")
    @ResponseStatus(HttpStatus.CREATED)
    public ImageAdded addImage(@PathVariable Long id, @RequestParam MultipartFile file) {
        return new ImageAdded(productService.addImage(id, file));
    }

    @PutMapping("/products/{id}/images/{imageId}/main")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void makeMainImage(@PathVariable Long id, @PathVariable String imageId) {
        productService.makeMainImage(id, imageId);
    }

    @DeleteMapping("/products/{id}/images/{imageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeImage(@PathVariable Long id, @PathVariable String imageId) {
        productService.removeImage(id, imageId);
    }

    @PostMapping("/options/{id}/stock")
    public StockResponse adjustStock(@PathVariable Long id, @Valid @RequestBody StockRequest request) {
        return new StockResponse(productService.adjustStock(id, request.change()));
    }
}
